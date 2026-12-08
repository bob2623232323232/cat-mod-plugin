package dev.cat;

/** One "when they say X, do Y" line. */
public class Rule {
    public String phrase = "";
    public Action action = Action.SIT;
    public String arg = "";
    public boolean on = true;

    public Rule() {}

    public Rule(String phrase, Action action, String arg) {
        this.phrase = phrase;
        this.action = action;
        this.arg = arg;
    }
}
