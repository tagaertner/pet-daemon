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

    // Pet rules constant that do not change
    private static final int FEED_AMOUNT = 30;        // hunger removed per feeding
    private static final int AWAKE_HUNGER = 10;       // hunger added per tick while awake
    private static final int ASLEEP_HUNGER = 3;       // hunger added per tick while asleep
    private static final int MAX_HUNGER = 100;        // starving: the pet dies here
    private static final int HUNGRY_AT = 70;          // send a "feed me" notification
    private static final int PECKISH_AT = 40;         // "getting peckish" mood
    private static final int MESSY_AT = 3;            // send a "clean me" notification
    private static final int MAX_POOPS = 5;           // more than this and the pet dies

    // Pixel sleeps from 10 pm to 8 am Eastern
    private boolean isAsleep() {
        int hour = ZonedDateTime.now(ZoneId.of("America/New_York")).getHour();
        return hour >= 22 || hour < 8;
    }

    // True if the key in the URL doesn't match Pixel's secret key
    private boolean wrongKey(String givenKey) {
        return key.isBlank() || !key.equals(givenKey);
    }

    // Builds a full link to one of Pixel's pages, with the secret key attached
    private String link(String path){
        return baseUrl + path + "?key=" + key;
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

        // 2. Clean the name: trim spaces, max 20 characters, safe for HTML
        name = PetName.clean(name);

        // 3. Load the pet
         Pet pet = store.load();

        // 4. A dead pet can't be renamed: return a message telling them to hatch a new egg
        if (!pet.alive()){
             return pages.page("💀", pet.name() + " died! Do you want to hatch a new egg 🐣");
        }
        // 5. Make a new Pet with the new name, copying everything else, and save it
        Pet renamed = pet.withName(name);
        store.save(renamed);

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
        if (poops >= MESSY_AT) {
            message = "I made a mess! " + "💩".repeat(poops) + " Please clean me.";
        } else if (pet.hunger() >= HUNGRY_AT) {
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
        Pet fed = pet.withHunger(Math.max(0, pet.hunger() - FEED_AMOUNT));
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

        // Check the clock once so the whole tick uses the same answer
        boolean asleep = isAsleep();

        // 2. Pick how much hunger to add (less while asleep)
        int amount;
        if (asleep) {
            amount = ASLEEP_HUNGER;
        } else {
            amount = AWAKE_HUNGER;
        }

        // 3. Raise the hunger (capped at MAX_HUNGER), and save it
        Pet ticked = pet.withHunger(Math.min(MAX_HUNGER, pet.hunger() + amount));
        store.save(ticked);

        // 4. Poop while awake, a 1 in 3 chance each tick
        int randomPoop = (int) (Math.random() * 3);
        if (!asleep && randomPoop == 0) {
            store.addPoop();
        }

        // 5. Death: starved, or too much poop
        if (ticked.hunger() == MAX_HUNGER || store.countPoop() > MAX_POOPS) {
            Pet dead = ticked.withAlive(false);
            store.save(dead);
            pushover.send(ticked.name(), "Why me??? 😢 Tap to hatch a new egg.", link("/hatch"));
            return pages.page("👻", ticked.name() + " died. 😢");
        }

        // 6. Notify: hungry
        if (!asleep && ticked.hunger() >= HUNGRY_AT) {
            pushover.send(ticked.name(), "I'm hungry, feed me! 🍽️", link("/"));
        }

        // 7. Notify: messy
        if (!asleep && store.countPoop() >= MESSY_AT) {
            pushover.send(ticked.name(), "I made a mess... 💩 Tap to clean.", link("/"));
        }

        // 8. return a message showing how Pixel feels
        String mood;
        if (asleep) {
            mood = "Zzz... dreaming of snacks 😴";
        } else if (ticked.hunger() >= HUNGRY_AT) {
            mood = "I'm STARVING 😫";
        } else if (ticked.hunger() >= PECKISH_AT) {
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

        // Clean the name: trim spaces, max 20 characters, safe for HTML
        name = PetName.clean(name);

        Pet baby = new Pet(name, 0, true, Instant.now());
        store.save(baby);
        return pages.page("🐣", "A new egg hatched! Meet " + baby.name() + ".");
    }
}