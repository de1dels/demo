package com.spoon.demo.model;

/**
 * Simple student model with parsing helpers.
 * Example CSV line: "Zimmermann-Downie, Sophia",2026SophiaZD@chapin.edu
 */
public class Student {
    private final String firstName;
    private final String lastName;
    private final String email;
    private boolean alive = true;
    private int kills = 0;

    /**
     * Construct from last name, first name and email.
     * Note: parameter order is (lastName, firstName, email).
     */
    /**
     * Primary constructor with alive/kills state.
     * Note: parameter order is (lastName, firstName, email, alive, kills).
     */
    public Student(String lastName, String firstName, String email, boolean alive, int kills) {
        this.firstName = firstName == null ? "" : firstName.trim();
        this.lastName = lastName == null ? "" : lastName.trim();
        this.email = email == null ? "" : email.trim();
        this.alive = alive;
        this.kills = Math.max(0, kills);
    }

    /**
     * Backwards-compatible constructor (defaults alive=true, kills=0)
     */
    public Student(String lastName, String firstName, String email) {
        this(lastName, firstName, email, true, 0);
    }

    /**
     * Construct by supplying the name in "Last, First" format and an email.
     * Example: new Student("Zimmermann-Downie, Sophia", "2026SophiaZD@chapin.edu")
     */
    public Student(String lastCommaFirst, String email) {
        this(splitLastCommaFirst(lastCommaFirst)[0], splitLastCommaFirst(lastCommaFirst)[1], email, true, 0);
    }

    private static String[] splitLastCommaFirst(String lastCommaFirst) {
        String last = "";
        String first = "";
        if (lastCommaFirst != null) {
            String[] parts = lastCommaFirst.split(",", 2);
            last = parts.length > 0 ? parts[0].trim() : "";
            first = parts.length > 1 ? parts[1].trim() : "";
        }
        return new String[]{last, first};
    }

    /**
     * Parse a CSV line of the form:
     *   Last, First,email@example.com
     * Handles quoted names and simple unquoted lines.
     */
    public static Student fromCsv(String csvLine) {
        if (csvLine == null) return new Student("", "", "");
        String line = csvLine.trim();
        String namePart;
        String emailPart = "";
        // Handle several CSV shapes:
        // 1) "Last, First",email@example.com
        // 2) Last,First,email@example.com   (three columns)
        // 3) Last, First, email@example.com (three columns with spaces)
        // 4) Last, email@example.com (two columns where name has no comma)
        if (line.startsWith("\"")) {
            // quoted name field which may contain a comma
            int endQuoteComma = line.indexOf("\",");
            if (endQuoteComma > 0) {
                namePart = line.substring(1, endQuoteComma);
                emailPart = line.substring(endQuoteComma + 2).trim();
            } else {
                int endQuote = line.indexOf('"', 1);
                if (endQuote > 0) {
                    namePart = line.substring(1, endQuote);
                    if (line.length() > endQuote + 1) emailPart = line.substring(endQuote + 1).replaceFirst("^,", "").trim();
                    else emailPart = "";
                } else {
                    namePart = line.replaceAll("\"", "").trim();
                }
            }
            String[] parts = splitLastCommaFirst(namePart);
            return new Student(parts[0], parts[1], emailPart);
        }

        // Not a quoted name — split on commas and trim parts
        String[] cols = line.split(",");
        for (int i = 0; i < cols.length; i++) cols[i] = cols[i].trim().replaceAll("^\"|\"$", "");

        if (cols.length >= 3) {
            // Assume Last, First, Email (3+ columns — join any extra columns into email)
            String last = cols[0];
            String first = cols[1];
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < cols.length; i++) {
                if (sb.length() > 0) sb.append(",");
                sb.append(cols[i]);
            }
            emailPart = sb.toString().trim();
            return new Student(last, first, emailPart);
        } else if (cols.length == 2) {
            // Could be: "Last, First",email  (but we handled quoted), or Last,Email
            namePart = cols[0];
            emailPart = cols[1];
            String[] parts = splitLastCommaFirst(namePart);
            return new Student(parts[0], parts[1], emailPart);
        } else if (cols.length == 1) {
            // Only one column — treat as name only
            String[] parts = splitLastCommaFirst(cols[0]);
            return new Student(parts[0], parts[1], "");
        }

        // Fallback
        return new Student("", "", "");
    }

    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }

    public boolean isAlive() { return alive; }
    public void setAlive(boolean alive) { this.alive = alive; }

    public int getKills() { return kills; }
    public void setKills(int kills) { this.kills = Math.max(0, kills); }

    @Override
    public String toString() {
        return String.format("Student[first=%s,last=%s,email=%s,alive=%s,kills=%d]", firstName, lastName, email, alive, kills);
    }
}
