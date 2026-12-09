package com.tami.pet_daemon;

import java.time.Instant;

public record Pet( 
    String name, 
    int hunger, 
    boolean alive, 
    Instant bornAt

) {
    // Make a copy of this pet with a different hunger
    public Pet withHunger(int newHunger){
        return new Pet(name, newHunger, alive, bornAt);
    }

    // Make a copy of this pet with a different name
    public Pet withName(String newName){
        return new Pet(newName, hunger, alive,bornAt);
    }

    // Make a copy of this pet that is alive or dead
    public Pet withAlive(boolean newAlive){
        return new Pet(name, hunger,newAlive, bornAt);
    }
}
