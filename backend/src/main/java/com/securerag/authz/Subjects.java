package com.securerag.authz;

import java.util.regex.Pattern;

/** OpenFGA subject syntax: user:<id>, group:<id>#member, project:<id>#member. */
public final class Subjects {

    private static final String ID = "[A-Za-z0-9_.@-]+";
    private static final Pattern USER = Pattern.compile("^user:" + ID + "$");
    private static final Pattern SUBJECT =
            Pattern.compile("^(user:" + ID + "|(group|project):" + ID + "#member)$");
    private static final Pattern CONTAINER = Pattern.compile("^(group|project):" + ID + "$");

    private Subjects() {
    }

    public static String user(String userId) {
        return "user:" + userId;
    }

    public static boolean isUser(String subject) {
        return subject != null && USER.matcher(subject).matches();
    }

    public static String userId(String subject) {
        return subject.substring("user:".length());
    }

    public static String requireSubject(String subject) {
        if (subject == null || !SUBJECT.matcher(subject).matches()) {
            throw new InvalidSubjectException(subject);
        }
        return subject;
    }

    public static String requireContainer(String container) {
        if (container == null || !CONTAINER.matcher(container).matches()) {
            throw new InvalidSubjectException(container);
        }
        return container;
    }
}
