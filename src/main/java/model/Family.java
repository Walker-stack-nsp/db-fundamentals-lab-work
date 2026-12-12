package model;

import java.util.UUID;

/**
 * A family as stored. The id is null until the family has been saved, because the database generates it.
 */
public record Family(UUID id, String name, String phoneNumber, String email, String residentialAddress) {

    public static Family unsaved(String name, String phoneNumber, String email, String residentialAddress) {
        return new Family(null, name, phoneNumber, email, residentialAddress);
    }
}
