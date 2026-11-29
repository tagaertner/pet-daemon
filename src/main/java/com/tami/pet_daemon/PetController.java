package com.tami.pet_daemon;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
@RequestMapping(produces = "text/html;charset=UTF-8")
public class PetController {

    private final PetStore store;
    private final PushoverClient pushover;
    private final String baseUrl;
    private final String key;

    // Pixel sleeps from 10 pm to 8 am Eastern
    private boolean isAsleep() {
        int hour = ZonedDateTime.now(ZoneId.of("America/New_York")).getHour();
        return hour >= 22 || hour < 8;
    }

    // True if the key in the URL doesn't match Pixel's secret key
    private boolean wrongKey(String givenKey) {
        return key.isBlank() || !key.equals(givenKey);
    }

    // Builds a phone-friendly page: a big bouncing pet, a message, and buttons
    // Only used AFTER the key check passes, because the buttons contain the key
    private String page(String face, String message) {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <style>
                body { font-family: sans-serif; text-align: center; padding: 40px 20px; background: #fdf6ff; }
                .pet { font-size: 120px; display: inline-block; animation: bounce 0.5s ease-in-out infinite alternate; }
                @keyframes bounce { from { transform: translateY(0); } to { transform: translateY(-25px); } }
                .msg { font-size: 28px; margin: 30px 0; }
                a { display: block; font-size: 24px; padding: 18px; margin: 14px auto; max-width: 300px;
                    background: #7F77DD; color: white; border-radius: 16px; text-decoration: none; }
              </style>
            </head>
            <body>
              <div class="pet">%s</div>
              <div class="msg">%s</div>
              <a href="/feed?key=%s">🍖 Feed</a>
              <a href="/clean?key=%s">🧹 Clean</a>
            </body>
            </html>
            """.formatted(face, message, key, key);
    }

    // The page strangers see: no buttons, so the secret key never appears
    private String locked() {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
            </head>
            <body style="font-family: sans-serif; text-align: center; padding: 40px 20px;">
              <div style="font-size: 120px;">🔒</div>
              <div style="font-size: 28px;">Nope. Wrong key. 🔒</div>
            </body>
            </html>
            """;
    }

    public PetController(PetStore store, PushoverClient pushover,
                         @Value("${pet.base-url}") String baseUrl,
                         @Value("${pet.key}") String key) {
        this.store = store;
        this.pushover = pushover;
        this.baseUrl = baseUrl;
        this.key = key;
    }


    @GetMapping("/rename")
    public String rename(@RequestParam(name = "key", defaultValue = "") String givenKey,
                        @RequestParam(defaultValue = "Pixel") String name) {
        // 1. Stop if the key is wrong
        if (wrongKey(givenKey)){
            return locked();
        }

        // 2. Keep the name to 20 characters max, then escape it
        if (name.length() > 20){
            name = name.substring(0, 20);
        }
        name = HtmlUtils.htmlEscape(name);

        // 3. Load the pet
         Pet pet = store.load();

        // 4. A dead pet can't be renamed: return a message telling them to hatch a new egg
        if (!pet.alive()){
             return page("💀", pet.name() + " died! Do you want to hatch a new egg 🐣");
        }
        // 5. Make a new Pet with the new name, copying everything else, and save it
        Pet rename = new Pet(
            name,
            pet.hunger(),
            pet.alive(),
            pet.bornAt()
        );
        store.save(rename);

        // 6. Return a page saying the new name
        return page("🐥", pet.name() + " is now called " + name + "! 🎉");
    }

    @GetMapping("/")
    public String home(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return locked();
        }
        // Just show Pixel. Looking never changes anything.
        Pet pet = store.load();
        if (!pet.alive()) {
            return page("🪦", "R.I.P. " + pet.name() + " 💔");
        }
        
    // Tell the owner what Pixel needs most right now
        int poops = store.countPoop();
        String message;
        if (poops >= 3) {
            message = "I made a mess! " + "💩".repeat(poops) + " Please clean me.";
        } else if (pet.hunger() >= 70) {
            message = "I'm STARVING! Please feed me. Hunger: " + pet.hunger();
        } else {
            message = pet.name() + " is waiting for you. Hunger: " + pet.hunger() + " " + "💩".repeat(poops);
        }
        return page("🐥", message);   
}

    @GetMapping("/feed")
    public String feed(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return locked();
        }
        // 1. load the pet
        Pet pet = store.load();
        // 2. make a new Pet with lower hunger (never below 0)
        Pet fed = new Pet(
            pet.name(),
            Math.max(0, pet.hunger() - 30),
            pet.alive(),
            pet.bornAt()
        );
        // 3. save it
        store.save(fed);
        // 4. return a message
        return page("🐥", "Crunch, crunch! Hunger: " + fed.hunger());
    }

    @GetMapping("/tick")
    public String tick(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return locked();
        }

        Pet pet = store.load();

        // 1. if the pet is dead, return a message and stop
        if (!pet.alive()) {
            return page("🪦", "R.I.P. " + pet.name() + " 💔");
        }

        // 2. pick how much hunger to add: 3 if asleep, 10 if awake
        int amount;
        if (isAsleep()) {
            amount = 3;
        } else {
            amount = 10;
        }

        // 3. make a new Pet with the higher hunger (never above 100), save it
        Pet ticked = new Pet(
            pet.name(),
            Math.min(100, pet.hunger() + amount),
            pet.alive(),
            pet.bornAt()
        );
        store.save(ticked);

        // 4. Poop while awake, a 1 in 3 chance each tick
        int randomPoop = (int) (Math.random() * 3);
        if (!isAsleep() && randomPoop == 0) {
            store.addPoop();
        }

      

        // 5. Death: starved, or too much poop
        if (ticked.hunger() == 100 || store.countPoop() > 5) {
            Pet dead = new Pet(
                ticked.name(),
                ticked.hunger(),
                false,
                ticked.bornAt()
            );
            store.save(dead);
            pushover.send(ticked.name(), "Why me??? 😢 Tap to hatch a new egg.", baseUrl + "/hatch?key=" + key);
            return page("👻", ticked.name() + " died. 😢");
        }

        // 6. Notify: hungry
        if (!isAsleep() && ticked.hunger() >= 70) {
            pushover.send(ticked.name(), "I'm hungry, feed me! 🍽️", baseUrl + "/?key=" + key);
        }

        // 7. Notify: messy
        if (!isAsleep() && store.countPoop() >= 3) {
            pushover.send(ticked.name(), "I made a mess... 💩 Tap to clean.", baseUrl + "/?key=" + key);
        }

        // 8. return a message showing how Pixel feels
        String mood;
        if (isAsleep()) {
            mood = "Zzz... dreaming of snacks 😴";
        } else if (ticked.hunger() >= 70) {
            mood = "I'm STARVING 😫";
        } else if (ticked.hunger() >= 40) {
            mood = "I'm getting peckish...";
        } else {
            mood = "I'm full and happy 😊";
        }
        return page("🐥", mood + " Hunger: " + ticked.hunger());
    }

    @GetMapping("/clean")
    public String clean(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return locked();
        }
        // Delete all the poop files from the disk
        store.cleanPoop();
        return page("✨", "Sparkling clean! Thank you!");
    }

    @GetMapping("/hatch")
    public String hatch(@RequestParam(name = "key", defaultValue = "") String givenKey,
                        @RequestParam(defaultValue = "Pixel") String name) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return locked();
        }
        Pet pet = store.load();

        // Don't replace a pet that is still alive
        if (pet.alive()) {
            return page("🐥", pet.name() + " is still alive! Go feed it instead.");
        }

        // Start fresh: clean up the old mess and hatch a new egg
        store.cleanPoop();

        // Keep the name to 20 characters max; cut off anything longer
        if (name.length() > 20) {
            name = name.substring(0, 20);
        }
        // Turn HTML characters like < and > into plain text so the name can't break the page
        name = HtmlUtils.htmlEscape(name);

        Pet baby = new Pet(name, 0, true, Instant.now());
        store.save(baby);
        return page("🐣", "A new egg hatched! Meet " + baby.name() + ".");
    }
}