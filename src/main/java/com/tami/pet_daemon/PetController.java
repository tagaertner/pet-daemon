package com.tami.pet_daemon;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PetController {

    private final PetStore store;
    private final PushoverClient pushover;
    private final String baseUrl;

    // Pixel sleeps from 10 pm to 8 am EST
    private boolean isAsleep(){
        int hour = ZonedDateTime.now(ZoneId.of("America/New_York")).getHour();
        return hour >= 22 || hour < 8;
    }

    public PetController(PetStore store, PushoverClient pushover,
                     @Value("${pet.base-url}") String baseUrl) {
        this.store = store;
        this.pushover = pushover;
        this.baseUrl = baseUrl;
    }

    @GetMapping("/feed")
    public String feed() {
        // 1. load the pet
        Pet pet = store.load();
        // 2. make a new Pet with lower hunger (never below 0)
        Pet fed = new Pet(
            pet.name(), 
            Math.max(0,pet.hunger()- 30),
            pet.alive(),
            pet.bornAt()
        );

        // 3. save it
        store.save(fed);
        // 4. return a message
        return "Crunch, crunch. Hunger: " + fed.hunger();
    }

    @GetMapping("/tick")
    public String tick() {
    Pet pet = store.load();

    // 1. if the pet is dead, return a message and stop
        if (!pet.alive()){
            return "R.I.P 🪦 💔 " + pet.name();
        }

    // 2. pick how much hunger to add: 3 if asleep, 10 if awake
        int amount;
        if(isAsleep()){
            amount = 3;
        }else{
            amount = 10;
        }
    // 3. make a new Pet with the higher hunger (never above 100), save it
        Pet ticked = new Pet(
            pet.name(), 
            Math.min(100,pet.hunger()+ amount),
            pet.alive(),
            pet.bornAt()
        );
        store.save(ticked);

    // 4. Poop while awake, a 1 in 3 chance each tick
        int randomPoop = (int) (Math.random() *3);
        if(!isAsleep() && randomPoop == 0){
            store.addPoop();
        }

    // 5. Death: starved, to too much poop
        if (ticked.hunger() == 100 || store.countPoop() > 5) {
            Pet dead = new Pet(
                ticked.name(),
                ticked.hunger(),
                false,
                ticked.bornAt()
    );
        store.save(dead);
        pushover.send(ticked.name(), "Why me??? 😢 Tap to hatch a new egg.", baseUrl + "/hatch");
        return ticked.name() + " died. 😢";
}

    //6. Notify: hungry
    if (!isAsleep() && ticked.hunger() >= 70){
        pushover.send(ticked.name(), "I'm hungry, feed me! 🍽️", baseUrl + "/feed");
    }

    // 7. Notify: messy
    if (!isAsleep() && store.countPoop() >= 3) {
        pushover.send(ticked.name(), "I made a mess... 💩 Tap to clean.", baseUrl + "/clean");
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
        return mood + " Hunger: " + ticked.hunger();
    }

    @GetMapping("/clean")
    public String clean() {
        // Delete all the poop files from the disk
        store.cleanPoop();
        return "Sparkling clean! ✨ Thank you!";
    }

    @GetMapping("/hatch")
    public String hatch() {
        Pet pet = store.load();

        // Don't replace a pet that is still alive
        if (pet.alive()) {
            return pet.name() + " is still alive! Go feed it instead.";
        }

        // Start fresh: clean up the old mess and hatch a new egg
        store.cleanPoop();
        Pet baby = new Pet("Pixel", 0, true, Instant.now());
        store.save(baby);
        return "🐣 A new egg hatched! Meet " + baby.name() + ".";
    }
}
