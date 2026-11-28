package com.tami.pet_daemon;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PetController {

    private final PetStore store;
    private final PushoverClient pushover;

    // Pixel sleeps from 10 am to 8 am EST
    private boolean isAsleep(){
        int hour = ZonedDateTime.now(ZoneId.of("America/New_York")).getHour();
        return hour >= 22 || hour < 8;
    }

    public PetController(PetStore store, PushoverClient pushover) {
        this.store = store;
        this.pushover = pushover;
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

    @GetMapping("/test-notify")
    public String testNotify() {
        pushover.send("Pixel", "Hello from Java!", "");
        return "Sent!";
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
        return pet.name() + " died. 😢";
}
    // 6. return a message showing how Pixel feels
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
}
