package fr.abysse.curse;

import java.util.SplittableRandom;

/** How a Narehate's chat messages come out: letters slurred, doubled, swapped or lost. Pure Java. */
public final class NarehateSpeech {
    private static final String GROWL = "rhgkx";

    private NarehateSpeech() {
    }

    public static String twist(String text, long seed) {
        SplittableRandom random = new SplittableRandom(seed);
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                out.append(c);
                continue;
            }
            double roll = random.nextDouble();
            if (roll < 0.12) {
                // Lost.
                continue;
            } else if (roll < 0.24) {
                out.append(c).append(Character.toLowerCase(c));
            } else if (roll < 0.36) {
                out.append(GROWL.charAt(random.nextInt(GROWL.length())));
            } else if (roll < 0.46 && i + 1 < text.length() && Character.isLetter(text.charAt(i + 1))) {
                out.append(text.charAt(i + 1)).append(c);
                i++;
            } else {
                out.append(random.nextDouble() < 0.2 ? Character.toUpperCase(c) : c);
            }
        }
        if (out.isEmpty()) {
            out.append("...");
        }
        return out.toString();
    }
}
