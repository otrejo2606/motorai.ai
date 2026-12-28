package ai.motoria.user.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferralCodeTest {

    @Test
    void codesAreEightUnambiguousCharacters() {
        for (int i = 0; i < 200; i++) {
            String code = ReferralService.randomCode();
            assertTrue(code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}"), code);
        }
    }
}
