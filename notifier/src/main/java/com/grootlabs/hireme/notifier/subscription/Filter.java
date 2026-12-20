package com.grootlabs.hireme.notifier.subscription;

/** The three filters a user can set. Each has a command of the same name. */
public enum Filter {
    KEYWORDS("keywords", "/keywords java, spring boot"),
    LOCATIONS("locations", "/locations bangalore, remote"),
    COMPANIES("companies", "/companies groww, cred");

    private final String field;
    private final String example;

    Filter(String field, String example) {
        this.field = field;
        this.example = example;
    }

    /** The field in {@code subscriptions}, and the name of the command. */
    public String field() {
        return field;
    }

    /** How to use the command, shown when the input is wrong. */
    public String example() {
        return example;
    }
}
