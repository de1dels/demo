package com.spoon.demo.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Simple Group model used by controllers and front-end pages.
 * Now includes a mutable list of Student objects that can be populated by controllers.
 */
public class Group {
    private final int id;
    private final String name;
    private final String color;
    private final List<Student> students = new ArrayList<>();

    public Group(int id, String name, String color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getColor() { return color; }

    /**
     * Add a student to this group. Duplicate check is the caller's responsibility.
     */
    public void addStudent(Student s) {
        if (s != null) students.add(s);
    }

    /**
     * Remove a student from this group.
     */
    public boolean removeStudent(Student s) {
        return students.remove(s);
    }

    /**
     * Returns an unmodifiable view of students in this group.
     */
    public List<Student> getStudents() {
        return Collections.unmodifiableList(students);
    }
}
