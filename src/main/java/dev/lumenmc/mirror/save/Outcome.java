package dev.lumenmc.mirror.save;

/** What to tell the player after a save attempt: {@code message} is already translated; {@code result} is null for local refusals. */
public record Outcome(boolean ok, String message, SaveResult result) {
    public static Outcome fail(String message) {
        return new Outcome(false, message, null);
    }
}
