package com.tami.pet_daemon;
import org.springframework.web.util.HtmlUtils;

public class PetName {
    // Keep a name 20 characters max, then make it safe to show in HTMS\L
    public static String clean(String name){

        // If name is left empty: Pixel is the fall back
        name = name.trim();
        if (name.isEmpty()) {
         name = "Pixel";
        }
        
        if (name.length() > 20){
            name = name.substring(0,20);
        }
        return HtmlUtils.htmlEscape(name);
    }
}
