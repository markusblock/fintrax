package org.fintrax.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Compares profile paths after resolving existing and dangling symbolic links. */
public final class ProfilePathIsolation {
    private ProfilePathIsolation() {
    }

    public static boolean overlaps(Path first, Path second) throws IOException {
        Path resolvedFirst = resolveSymbolicLinks(first, 0);
        Path resolvedSecond = resolveSymbolicLinks(second, 0);
        return resolvedFirst.startsWith(resolvedSecond) || resolvedSecond.startsWith(resolvedFirst);
    }

    private static Path resolveSymbolicLinks(Path path, int linksFollowed) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        Path resolved = absolute.getRoot();
        for (int index = 0; index < absolute.getNameCount(); index++) {
            Path next = resolved.resolve(absolute.getName(index));
            if (Files.isSymbolicLink(next)) {
                if (linksFollowed >= 40) {
                    throw new IOException("Too many symbolic links while checking " + path);
                }
                Path target = Files.readSymbolicLink(next);
                Path replacement = target.isAbsolute() ? target : resolved.resolve(target);
                for (int remainder = index + 1; remainder < absolute.getNameCount(); remainder++) {
                    replacement = replacement.resolve(absolute.getName(remainder));
                }
                return resolveSymbolicLinks(replacement, linksFollowed + 1);
            }
            resolved = next;
        }
        return resolved.normalize();
    }
}
