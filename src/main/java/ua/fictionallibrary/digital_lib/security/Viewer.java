package ua.fictionallibrary.digital_lib.security;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

public record Viewer(UUID userId, Set<UserRole> roles) {

    private static final String ROLE_PREFIX = "ROLE_";

    public boolean has(UserRole role) {
        return roles.contains(role);
    }

    public boolean isStaff() {
        return has(UserRole.DIGITAL_ARCHIVE_DEPARTMENT) || has(UserRole.BOOK_DELIVERY_DEPARTMENT) || has(UserRole.ADMIN);
    }

    public static @Nullable Viewer of(@Nullable AppUserDetails user) {
        if (user == null) return null;
        Set<UserRole> roles = EnumSet.noneOf(UserRole.class);
        for (GrantedAuthority authority : user.getAuthorities()) {
            String name = authority.getAuthority();
            if (name != null && name.startsWith(ROLE_PREFIX))
                roles.add(UserRole.valueOf(name.substring(ROLE_PREFIX.length())));
        }
        return new Viewer(user.getId(), roles);
    }
}
