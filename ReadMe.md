# Pet Daemon 🐥

A tiny virtual pet that lives on a [Fly.io Sprite](https://fly.io/sprites), inspired by the Tamagotchi pets from the 90s. Pixel gets hungry, poops real files onto its own Linux disk, sleeps at night, and dies if you ignore it. It reaches you the only way a daemon can: push notifications on your phone.

Built for the Fly.io Hacksgiving hackathon, November 2026.

## Demo

▶️ [Watch the demo video](https://drive.google.com/file/d/1rxv8o5B-IOjkdTmLY0Q7riYqTpxt0UCR/view?usp=sharing)

## How it works

```
Fly Machine (every hour) → /tick on the Sprite → Pixel gets hungrier
                                                → maybe poops
                                                → maybe dies
                                                → Pushover connector → your phone
Your phone → tap the notification → Pixel's page → Feed or Clean → Pixel reacts
```

Pet Daemon uses two Fly.io products together:

- **A Sprite** is Pixel's home. The Java app runs there as a Sprite service, so it restarts on its own whenever the Sprite wakes up.
- **A scheduled Fly Machine** is Pixel's alarm clock. Once an hour it starts, calls `/tick`, and shuts down.
- **The Pushover connector** sends the notifications. The Pushover API token is stored in the Fly.io dashboard, not in the code and not on the Sprite.
- **The Sprite's disk** is Pixel's memory. State is saved in `pet.json`, and every poop is a real `poop_N.txt` file.

## What Pixel does

| Feature       | Rule                                                                      |
| ------------- | ------------------------------------------------------------------------- |
| Hunger        | Goes up 10 every hour while awake, 3 while asleep                         |
| Sleep         | 10 PM to 8 AM Eastern. No notifications at night.                         |
| Poop          | While awake, a 1 in 3 chance each hour of a new `poop_N.txt` file         |
| Death         | Hunger reaches 100, or more than 5 poop files                             |
| Notifications | Hungry (70+), messy (3+ poops), or dead, each with a link to Pixel's page |

## Endpoints

Every endpoint needs the secret key: `?key=<PET_KEY>`.

| Endpoint                         | What it does                                                                          |
| -------------------------------- | ------------------------------------------------------------------------------------- |
| `GET /?key=...`                  | Shows Pixel and what it needs. Looking never changes anything.                        |
| `GET /tick?key=...`              | One hour passes. Called by the scheduled Fly Machine.                                 |
| `GET /feed?key=...`              | Lowers hunger by 30                                                                   |
| `GET /clean?key=...`             | Deletes all poop files                                                                |
| `GET /hatch?key=...&name=Mochi`  | Hatches a new egg, only if the pet is dead. `name` is optional and defaults to Pixel. |
| `GET /rename?key=...&name=Mochi` | Gives a living pet a new name. Hunger and birthday stay the same.                     |

Every endpoint returns a small phone-friendly page with a bouncing pet and Feed and Clean buttons.

Notifications open `/`, not `/feed`. In the first version, opening the link fed Pixel right away, so a page reload or a link preview could feed it two or three times by accident. Now a tap only shows Pixel, and the Feed and Clean buttons do the work.

## Security

The Sprite URL is public, so every endpoint checks a secret key before doing anything.

- **Without the key**, the app returns a locked page with no buttons, so the key is never shown to strangers.
- **Notification links** have the key built in, so tapping a notification just works.
- **Pet names** come from the URL, so they are cut to 20 characters and HTML-escaped before they are shown on the page.
- **The Pushover API token** is stored in the Fly.io connector, not in the code and not on the Sprite.

## Tech stack

- Java 21, Spring Boot 4
- Jackson 3 for reading and writing `pet.json`
- Spring `RestClient` for calling Pushover
- Fly.io Sprite with the Pushover connector
- Scheduled Fly Machine for the hourly tick
- GitHub Actions for a manual tick button

## Project structure

```
pet-daemon/
├── .github/
│   └── workflows/
│       └── tick.yml                  # Manual "Run workflow" button that calls /tick
├── src/
│   └── main/
│       ├── java/com/tami/pet_daemon/
│       │   ├── PetDaemonApplication.java   # Starts the app
│       │   ├── Pet.java                    # Pixel's data: name, hunger, alive, birth time
│       │   ├── PetStore.java               # Saves and loads pet.json, manages poop files
│       │   ├── PetController.java          # The endpoints and the pet's rules
│       │   └── PushoverClient.java         # Sends notifications through the connector
│       └── resources/
│           └── application.properties      # Connector URL, user key, secret key, Sprite URL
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

Make a secret key and save it in a `.env` file (this file is in `.gitignore`):

```bash
echo "PET_KEY=$(openssl rand -hex 16)" >> .env
```

Load it and start the app:

```bash
export $(cat .env | xargs)
./gradlew bootRun
```

Then open `http://localhost:8080/?key=<PET_KEY>`. Notifications only work on the Sprite, because the connector gateway only accepts requests from an authorized Sprite. Locally, the app logs `Notification failed` and keeps going.

## Deploy to a Sprite

1. Create a Sprite and add the Pushover connector in the Fly.io dashboard. Give the Sprite access with a name prefix.
2. Set your connector URL and site URL in `src/main/resources/application.properties`:

   ```properties
   pushover.gateway-url=https://api.sprites.dev/v1/gateway/pushover/<connection_id>
   pushover.user-key=${PUSHOVER_USER_KEY:}
   pet.base-url=https://<your-sprite>.sprites.app
   pet.key=${PET_KEY:}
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
     --args "-jar,/home/sprite/pet-daemon/build/libs/pet-daemon-0.0.1-SNAPSHOT.jar,--pushover.user-key=<your_user_key>,--pet.key=<your_pet_key>" \
     --http-port 8080
   ```

   Replace both placeholders with your real values. If the placeholder text is left in, it becomes the key.

5. Make the URL public: `sprite url update --auth public -s <your-sprite>`

## Schedule the hourly tick

The hourly tick runs on a scheduled Fly Machine, a tiny container that starts once an hour, runs `curl` on `/tick`, and stops.

1. Install `flyctl` and log in:

   ```bash
   curl -L https://fly.io/install.sh | sh
   fly auth login
   ```

2. Create an app to hold the ticker:

   ```bash
   fly apps create pet-daemon-ticker
   ```

3. Create the scheduled machine:

   ```bash
   fly machine run curlimages/curl \
     -a pet-daemon-ticker \
     --schedule hourly \
     --restart no \
     --region iad \
     -- -fsS "https://<your-sprite>.sprites.app/tick?key=<your_pet_key>"
   ```

   `--restart no` makes it run once and stop each hour. The hour is counted from when the machine is created.

4. Check that the schedule is saved:

   ```bash
   fly machine status <machine_id> -a pet-daemon-ticker --display-config | grep schedule
   ```

5. After the next run, check that hunger went up with `cat ~/pet.json` on the Sprite. A successful run alone is not proof, because the locked page also returns a success code.

I first used a GitHub Actions schedule for the hourly tick, but GitHub runs scheduled workflows on a best-effort basis, and on this repo it skipped hours at a time. The scheduled Fly Machine has been more reliable.

## Manual tick (optional)

`.github/workflows/tick.yml` adds a **Run workflow** button in the Actions tab, which is handy for demos. To use it, add a repository secret named `PET_KEY` (Settings, then Secrets and variables, then Actions) and set your Sprite URL in the file:

```yaml
run: curl -fsS --retry 3 --retry-delay 10 --max-time 60 "https://<your-sprite>.sprites.app/tick?key=${{ secrets.PET_KEY }}" > /dev/null
```

## License

MIT
