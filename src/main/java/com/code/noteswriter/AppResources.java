package com.code.noteswriter;

import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/** Resolves layouts and images consistently for packaged and IDE launches. */
final class AppResources {
    private static final String PACKAGE_PATH = "com/code/noteswriter/";

    private AppResources() { }

    static URL find(String name) {
        return find(name, AppResources.class::getResource);
    }

    static URL find(String name, Function<String, URL> classpathLookup) {
        URL bundled = classpathLookup.apply("/" + PACKAGE_PATH + name);
        if (bundled != null) return bundled;
        // An IDE compilation may copy Java classes without the resources.
        for (Path root : List.of(Path.of("src", "main", "resources"),
                Path.of("out", "production", "NotesWriter"), Path.of("target", "classes"))) {
            Path file = root.resolve(PACKAGE_PATH).resolve(name);
            if (Files.isRegularFile(file)) {
                try {
                    return file.toUri().toURL();
                } catch (MalformedURLException exception) {
                    throw new IllegalStateException("Ungültiger Ressourcenpfad: " + file, exception);
                }
            }
        }
        return null;
    }
}
