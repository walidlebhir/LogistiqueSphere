package org.saas.logisphere.identity.dto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Données d'inscription. Le mot de passe est en clair ici et n'est jamais stocké tel quel. */
public record NewUser(String email, String password, String firstName, String lastName, String phone, String locale) {

    @Override
    public String toString() {
        return "NewUser[email=" + email + ", password=***]";
    }
}
