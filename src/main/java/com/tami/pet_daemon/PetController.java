package com.tami.pet_daemon;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PetController {

    private final PetStore store;
    private final PushoverClient pushover;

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
}
