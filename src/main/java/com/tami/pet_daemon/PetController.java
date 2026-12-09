package com.tami.pet_daemon;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(produces = "text/html;charset=UTF-8")
public class PetController {

    private final PetStore store;
    private final PushoverClient pushover;
    private final String baseUrl;
    private final String key;
    private final PetPages pages;

    // Pixel sleeps from 10 pm to 8 am Eastern
    private boolean isAsleep() {
        int hour = ZonedDateTime.now(ZoneId.of("America/New_York")).getHour();
        return hour >= 22 || hour < 8;
    }

    // True if the key in the URL doesn't match Pixel's secret key
    private boolean wrongKey(String givenKey) {
        return key.isBlank() || !key.equals(givenKey);
    }

    public PetController(PetStore store, PetPages pages, PushoverClient pushover,
                         @Value("${pet.base-url}") String baseUrl,
                         @Value("${pet.key}") String key) {
        this.store = store;
        this.pushover = pushover;
        this.baseUrl = baseUrl;
        this.key = key;
        this.pages = pages;
    }

    @GetMapping("/rename")
    public String rename(@RequestParam(name = "key", defaultValue = "") String givenKey,
                        @RequestParam(defaultValue = "Pixel") String name) {
        // 1. Stop if the key is wrong
        if (wrongKey(givenKey)){
            return pages.locked();
        }

        // 2. Keep the name to 20 characters max, then escape it
        name = PetName.clean(name);

        // 3. Load the pet
         Pet pet = store.load();

        // 4. A dead pet can't be renamed: return a message telling them to hatch a new egg
        if (!pet.alive()){
             return pages.page("💀", pet.name() + " died! Do you want to hatch a new egg 🐣");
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
        return pages.page("🐥", pet.name() + " is now called " + name + "! 🎉");
    }

    @GetMapping("/")
    public String home(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return pages.locked();
        }
        // Just show Pixel. Looking never changes anything.
        Pet pet = store.load();
        if (!pet.alive()) {
            return pages.page("🪦", "R.I.P. " + pet.name() + " 💔");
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
        return pages.page("🐥", message);   
}

    @GetMapping("/feed")
    public String feed(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return pages.locked();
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
        return pages.page("🐥", "Crunch, crunch! Hunger: " + fed.hunger());
    }

    @GetMapping("/tick")
    public String tick(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return pages.locked();
        }

        Pet pet = store.load();

        // 1. if the pet is dead, return a message and stop
        if (!pet.alive()) {
            return pages.page("🪦", "R.I.P. " + pet.name() + " 💔");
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
            return pages.page("👻", ticked.name() + " died. 😢");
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
        return pages.page("🐥", mood + " Hunger: " + ticked.hunger());
    }

    @GetMapping("/clean")
    public String clean(@RequestParam(name = "key", defaultValue = "") String givenKey) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return pages.locked();
        }
        // Delete all the poop files from the disk
        store.cleanPoop();
        return pages.page("✨", "Sparkling clean! Thank you!");
    }

    @GetMapping("/hatch")
    public String hatch(@RequestParam(name = "key", defaultValue = "") String givenKey,
                        @RequestParam(defaultValue = "Pixel") String name) {
        // Stop if the key is wrong
        if (wrongKey(givenKey)) {
            return pages.locked();
        }
        Pet pet = store.load();

        // Don't replace a pet that is still alive
        if (pet.alive()) {
            return pages.page("🐥", pet.name() + " is still alive! Go feed it instead.");
        }

        // Start fresh: clean up the old mess and hatch a new egg
        store.cleanPoop();

        // Keep the name to 20 characters max; cut off anything longer
        name = PetName.clean(name);

        Pet baby = new Pet(name, 0, true, Instant.now());
        store.save(baby);
        return pages.page("🐣", "A new egg hatched! Meet " + baby.name() + ".");
    }
}