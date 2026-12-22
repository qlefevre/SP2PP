package com.github.qlefevre.sp2pp.settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Liste des favoris (balise bookmarks), vide à ce jour.
 */
public class Bookmarks {
    private List<Bookmark> bookmark = new ArrayList<>();

    public Bookmarks() {
    }

    public List<Bookmark> getBookmark() {
        return bookmark;
    }

    public void setBookmark(List<Bookmark> bookmark) {
        this.bookmark = bookmark;
    }
}