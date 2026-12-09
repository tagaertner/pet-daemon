package com.tami.pet_daemon;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Builds the HTML pages the app shows. The controller decides WHAT to show; this class decides HOW it looks.
@Component
public class PetPages {

    private final String key;

    public PetPages(@Value("${pet.key}") String key) {
        this.key = key;
    }

     // Builds a phone-friendly page: a big bouncing pet, a message, and buttons
    // Only used AFTER the key check passes, because the buttons contain the key
    public String page(String face, String message) {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <style>
                body { font-family: sans-serif; text-align: center; padding: 40px 20px; background: #fdf6ff; }
                .pet { font-size: 120px; display: inline-block; animation: bounce 0.5s ease-in-out infinite alternate; }
                @keyframes bounce { from { transform: translateY(0); } to { transform: translateY(-25px); } }
                .msg { font-size: 28px; margin: 30px 0; }
                a { display: block; font-size: 24px; padding: 18px; margin: 14px auto; max-width: 300px;
                    background: #7F77DD; color: white; border-radius: 16px; text-decoration: none; }
              </style>
            </head>
            <body>
              <div class="pet">%s</div>
              <div class="msg">%s</div>
              <a href="/feed?key=%s">🍖 Feed</a>
              <a href="/clean?key=%s">🧹 Clean</a>
            </body>
            </html>
            """.formatted(face, message, key, key);
    }

    // The page strangers see: no buttons, so the secret key never appears
    public String locked() {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
            </head>
            <body style="font-family: sans-serif; text-align: center; padding: 40px 20px;">
              <div style="font-size: 120px;">🔒</div>
              <div style="font-size: 28px;">Nope. Wrong key. 🔒</div>
            </body>
            </html>
            """;
    }
}