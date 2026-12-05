package com.bondsphere;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AppTest {

    @Test
    void bannerShowsNameAndFilteredVersion() {
        String banner = App.banner();

        assertTrue(banner.matches("BondSphere \\d+\\.\\d+\\.\\d+"),
                "Unexpected banner: " + banner);
    }
}
