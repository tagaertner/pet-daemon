package com.tami.pet_daemon;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PetStore {

    private final JsonMapper mapper;
    // Save pet.json in the home folder so it's always found, no matter where the app starts
    private final Path file = Path.of(System.getProperty("user.home"), "pet.json"); 

    public PetStore(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public Pet load() {
        // if the file does NOT exist, make a new Pet, save it, and return it
        if (!Files.exists(file)){
            Pet newPet = new Pet("Pixel",  40,true, Instant.now());
            save(newPet);
            return newPet;
            // otherwise, read the file into a Pet and return it
        }else{
            return mapper.readValue(file.toFile(), Pet.class); 
        }
    }

    public void save(Pet pet) {
        // write the pet to the file
        mapper.writeValue(file.toFile(), pet);

    }
}