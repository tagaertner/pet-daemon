package com.tami.pet_daemon;

import java.nio.file.Files;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PetStore {

    private final JsonMapper mapper;

    // Save pet.json in the home folder so it's always found, no matter where the app starts
    private final Path file = Path.of(System.getProperty("user.home"), "pet.json"); 

    // Where pet.json and the poop files live
    private final Path home = Path.of(System.getProperty("user.home"));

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

    // how many poop files exist right now
    public int countPoop() {
         File[] allFiles = home.toFile().listFiles();
         
         if (allFiles == null){
            return 0;
         }
         int count = 0;
         for (File f : allFiles){
             // if this file's name starts with "poop_", add 1 to count
             if (f.getName().startsWith("poop_")){
                count+=1;
             }
         }
        return  count;
    }

    // create one new poop file
    public void addPoop() {
        // 1. Count the poops already on the disk and add 1, so the new one gets the next number
        int number = countPoop() +1;

        // 2. Make the new file's name (like "poop_3.txt") and put it in the home folder
        Path poopFile = home.resolve("poop_" + number + ".txt");

        // 3. Create the file with a poop emoji inside. If it fails, print why instead of crashing.
        try {
            Files.writeString(poopFile, "💩");
        } catch (IOException e) {
            System.out.println("Could not make poop: " + e.getMessage());
        }
    }

    // delete all poop files (for /clean later)
    public void cleanPoop() {
    File[] allFiles = home.toFile().listFiles();

        if (allFiles == null) {
            return;            
        }

        for (File f : allFiles) {
            if (f.getName().startsWith("poop_")) {
                // delete this file
                f.delete();

            }
    }
}
}