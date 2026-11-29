# Pet Daemon 🐥

A tiny virtual pet that lives on a [Fly.io Sprite](https://fly.io/sprites), inspired by the Tamagotchi pets from the 90s. Pixel gets hungry, poops real files onto its own Linux disk, sleeps at night, and dies if you ignore it. It reaches you the only way a daemon can: push notifications on your phone.

Built for the Fly.io Hacksgiving hackathon, November 2026.

## How it works

```
GitHub Actions (every hour) → /tick on the Sprite → Pixel gets hungrier
                                                   → maybe poops
                                                   → maybe dies
                                                   → Pushover connector → your phone
Your phone → tap the link → /feed, /clean, or /hatch → Pixel reacts
```

- **The Sprite** is Pixel's home. The Java app runs there as a Sprite service, so it restarts on its own whenever the Sprite wakes up.
- **The Pushover connector** sends the notifications. The Pushover API token is stored in the Fly.io dashboard, not in the code and not on the Sprite.
- **The Sprite's disk** is Pixel's memory. State is saved in `pet.json`, and every poop is a real `poop_N.txt` file.

## What Pixel does

| Feature       | Rule                                                                 |
| ------------- | -------------------------------------------------------------------- |
| Hunger        | Goes up 10 every hour while awake, 3 while asleep                    |
| Sleep         | 10 PM to 8 AM Eastern. No notifications at night.                    |
| Poop          | While awake, a 1 in 3 chance each hour of a new `poop_N.txt` file    |
| Death         | Hunger reaches 100, or more than 5 poop files                        |
| Notifications | Hungry (70+), messy (3+ poops), or dead, each with a tap-to-fix link |

## Endpoints

| Endpoint     | What it does                               |
| ------------ | ------------------------------------------ |
| `GET /tick`  | One hour passes. Called by GitHub Actions. |
| `GET /feed`  | Lowers hunger by 30                        |
| `GET /clean` | Deletes all poop files                     |
| `GET /hatch` | Hatches a new egg, only if Pixel is dead   |

Every endpoint returns a small phone-friendly page with a bouncing Pixel.

## Tech stack

- Java 21, Spring Boot 4
- Jackson 3 for reading and writing `pet.json`
- Spring `RestClient` for calling Pushover
- Fly.io Sprite with the Pushover connector
- GitHub Actions for the hourly tick

## Project structure

```
pet-daemon/
├── .github/
│   └── workflows/
│       └── tick.yml                  # Calls /tick every hour
├── src/
│   └── main/
│       ├── java/com/tami/pet_daemon/
│       │   ├── PetDaemonApplication.java   # Starts the app
│       │   ├── Pet.java                    # Pixel's data: name, hunger, alive, birth time
│       │   ├── PetStore.java               # Saves and loads pet.json, manages poop files
│       │   ├── PetController.java          # The endpoints and the pet's rules
│       │   └── PushoverClient.java         # Sends notifications through the connector
│       └── resources/
│           └── application.properties      # Connector URL, user key, Sprite URL
├── build.gradle
├── LICENSE
└── README.md
```

On the Sprite, Pixel's state lives in the home folder, outside the repo:

```
/home/sprite/
├── pet.json        # Pixel's current state
├── poop_1.txt      # 💩
└── poop_2.txt      # 💩
```

## Run it locally

```bash
./gradlew bootRun
```

Then open `http://localhost:8080/feed`. Notifications only work on the Sprite, because the connector gateway only accepts requests from an authorized Sprite. Locally, the app logs `Notification failed` and keeps going.

## Deploy to a Sprite

1. Create a Sprite and add the Pushover connector in the Fly.io dashboard. Give the Sprite access with a name prefix.
2. Set your connector URL and site URL in `src/main/resources/application.properties`:

```properties
pushover.gateway-url=https://api.sprites.dev/v1/gateway/pushover/<connection_id>
pushover.user-key=${PUSHOVER_USER_KEY:}
pet.base-url=https://<your-sprite>.sprites.app
```

3. On the Sprite, clone the repo and build the jar:

```bash
git clone https://github.com/tagaertner/pet-daemon.git
cd pet-daemon
./gradlew bootJar
```

4. Register the app as a service so it survives sleep. Use the full path to Java (`java -XshowSettings:properties -version` shows `java.home`):

```bash
sprite-env services create pet \
  --cmd <java.home>/bin/java \
  --args "-jar,/home/sprite/pet-daemon/build/libs/pet-daemon-0.0.1-SNAPSHOT.jar,--pushover.user-key=<your_user_key>" \
  --http-port 8080
```

5. Make the URL public: `sprite url update --auth public -s <your-sprite>`
6. Update the URL in `.github/workflows/tick.yml` so the hourly tick reaches your Sprite.

## License

MIT
