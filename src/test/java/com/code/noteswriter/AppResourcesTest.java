package com.code.noteswriter;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class AppResourcesTest {
    @Test
    void allImagesCanLoadWhenIdeOutputContainsNoResources() throws Exception {
        Path pictures = Path.of("src/main/resources/com/code/noteswriter/Bilder");
        try (var files = Files.list(pictures)) {
            for (Path picture : files.filter(path -> path.toString().endsWith(".png")).toList()) {
                var url = AppResources.find("Bilder/" + picture.getFileName(), name -> null);
                assertNotNull(url, picture.toString());
                assertNotNull(ImageIO.read(url), picture.toString());
            }
        }
        assertNotNull(AppResources.find("SzFenster.fxml", name -> null));
        assertNotNull(AppResources.find("logo.png", name -> null));
        assertNull(AppResources.find("Bilder/not-present.png", name -> null));
    }

    @Test
    void packagedResourcesHavePriority() throws Exception {
        var bundled = new java.net.URL("file:/bundled/D.png");
        assertEquals(bundled, AppResources.find("Bilder/D.png", name -> bundled));
        var actual = AppResources.find("Bilder/D.png");
        assertNotNull(actual);
        assertNotNull(ImageIO.read(actual));
    }
}
