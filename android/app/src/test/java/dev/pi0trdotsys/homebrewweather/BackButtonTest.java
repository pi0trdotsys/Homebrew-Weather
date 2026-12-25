package dev.pi0trdotsys.homebrewweather;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BackButtonTest {
    @Test
    public void backLeavesTheAppOnlyFromTheForecast() {
        assertTrue(BackButton.isForecast("https://localhost"));
        assertTrue(BackButton.isForecast("https://localhost/"));
        assertTrue(BackButton.isForecast("https://localhost/?x=1"));
        assertFalse(BackButton.isForecast("https://localhost/settings"));
        assertFalse(BackButton.isForecast("https://localhost/radar"));
        assertFalse(BackButton.isForecast("https://localhost/about"));
    }

    @Test
    public void anUnreadableAddressNeverTrapsAnyone() {
        assertTrue(BackButton.isForecast(null));
        assertTrue(BackButton.isForecast("not a url"));
    }
}
