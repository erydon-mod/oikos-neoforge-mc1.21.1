package com.oliver.oikos;

/** A binding has one set of book arrangements shared by both woods and their doors. */
public enum BookBinding {
    LEATHER("leather"),
    ALUM_TAWED("alum_tawed");

    private final String id;

    BookBinding(String id) {
        this.id = id;
    }

    public String shelfId(String wood) {
        return wood + "_" + id + "_bookshelf";
    }

    public String modelRoot() {
        // The first collection already uses block/books and block/join.
        return this == LEATHER ? "block/" : "block/" + id + "/";
    }
}
