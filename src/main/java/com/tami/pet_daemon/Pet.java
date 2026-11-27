package com.tami.pet_daemon;

import java.time.Instant;

public record Pet( 
    String name, 
    int hunger, 
    boolean alive, 
    Instant bornAt

) {
}
