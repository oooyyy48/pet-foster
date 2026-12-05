package com.pawneighbors.foster.community.model;

public enum ComplaintStatus {
    OPEN, IN_PROGRESS, RESOLVED, REJECTED;

    public boolean closed() {
        return this == RESOLVED || this == REJECTED;
    }
}
