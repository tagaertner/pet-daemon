package com.tami.pet_daemon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class PetNameTest {

    @Test
    void shortNameStaysTheSame() {
        assertEquals("Mochi", PetName.clean("Mochi"));
    }

    @Test
    void longNameIsCutTo20Characters() {
        assertEquals("Sir Wobblechops McNu", PetName.clean("Sir Wobblechops McNuggets"));
    }

   @Test
    void htmlIsEscaped() {
        assertEquals("&lt;b&gt;", PetName.clean("<b>"));
    }

    @Test
    void blankNameBecomesPixel() {
        // your turn: what does "   " become?
        assertEquals("Pixel" , PetName.clean("  "));
    }
}