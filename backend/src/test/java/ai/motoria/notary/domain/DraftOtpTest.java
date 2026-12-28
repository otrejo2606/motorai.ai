package ai.motoria.notary.domain;

import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.notary.exception.TransferErrorCodes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One-time code to accept a draft: 10 minutes, 5 attempts, limited and spaced resends (add-modulo-notarios D2). */
class DraftOtpTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration INTERVAL = Duration.ofSeconds(45);

    private DraftOtp issue() {
        return DraftOtp.issue(UUID.randomUUID(), UUID.randomUUID(), 3, TransferParty.BUYER, UUID.randomUUID(),
                "hash-ok", OtpChannel.SMS, "••• ••• 1234", NOW, TTL);
    }

    @Test
    void theRightCodeBeforeExpiryIsAccepted() {
        DraftOtp otp = issue();

        assertEquals(DraftOtp.Result.ACCEPTED, otp.verify("hash-ok", NOW.plus(Duration.ofMinutes(9)), 5));
        assertFalse(otp.isOpen());
        assertEquals(DraftOtp.Result.LOCKED, otp.verify("hash-ok", NOW.plus(Duration.ofMinutes(9)), 5));
    }

    @Test
    void aCodeExpiresAfterTenMinutes() {
        DraftOtp otp = issue();

        assertEquals(DraftOtp.Result.EXPIRED, otp.verify("hash-ok", NOW.plus(TTL), 5));
    }

    @Test
    void fiveWrongCodesCloseTheChallenge() {
        DraftOtp otp = issue();
        for (int attempt = 1; attempt < 5; attempt++) {
            assertEquals(DraftOtp.Result.INVALID, otp.verify("hash-bad", NOW, 5));
            assertEquals(5 - attempt, otp.remainingAttempts(5));
        }

        assertEquals(DraftOtp.Result.LOCKED, otp.verify("hash-bad", NOW, 5));
        assertEquals(DraftOtp.Result.LOCKED, otp.verify("hash-ok", NOW, 5));
        assertFalse(otp.isOpen());
    }

    @Test
    void aResendReplacesTheCodeAndRenewsTheExpiryButKeepsTheAttempts() {
        DraftOtp otp = issue();
        otp.verify("hash-bad", NOW, 5);
        Instant later = NOW.plus(Duration.ofMinutes(2));

        otp.resend("hash-new", OtpChannel.EMAIL, "c•••@motoria.demo", later, TTL, 4, INTERVAL);

        assertEquals(2, otp.getSends());
        assertEquals(4, otp.remainingAttempts(5), "a resend does not give new guesses");
        assertEquals(later.plus(TTL), otp.getExpiresAt());
        assertEquals(DraftOtp.Result.INVALID, otp.verify("hash-ok", later, 5));
        assertEquals(DraftOtp.Result.ACCEPTED, otp.verify("hash-new", later, 5));
    }

    @Test
    void resendingCannotMultiplyTheGuesses() {
        DraftOtp otp = issue();
        Instant at = NOW;
        for (int index = 0; index < 4; index++) {
            otp.verify("hash-bad", at, 5);
        }
        at = at.plus(Duration.ofMinutes(1));
        otp.resend("hash-new", OtpChannel.SMS, "8•••", at, TTL, 4, INTERVAL);
        assertEquals(DraftOtp.Result.LOCKED, otp.verify("hash-bad", at, 5), "the fifth wrong code locks it");
        assertFalse(otp.isOpen());
    }

    @Test
    void resendsAreLimitedAndSpaced() {
        DraftOtp otp = issue();

        QuotaExceededException soon = assertThrows(QuotaExceededException.class,
                () -> otp.resend("h2", OtpChannel.SMS, "m", NOW.plusSeconds(10), TTL, 4, INTERVAL));
        assertEquals(TransferErrorCodes.CASE_OTP_RESEND_TOO_SOON, soon.getCode());

        Instant at = NOW;
        for (int send = 2; send <= 4; send++) {
            at = at.plus(Duration.ofMinutes(1));
            otp.resend("h" + send, OtpChannel.SMS, "m", at, TTL, 4, INTERVAL);
        }
        Instant last = at.plus(Duration.ofMinutes(1));
        QuotaExceededException limit = assertThrows(QuotaExceededException.class,
                () -> otp.resend("h5", OtpChannel.SMS, "m", last, TTL, 4, INTERVAL));
        assertEquals(TransferErrorCodes.CASE_OTP_RESEND_LIMIT, limit.getCode());
    }

    @Test
    void closingTheChallengeForANewVersionStopsTheCode() {
        DraftOtp otp = issue();

        otp.close(NOW);

        assertFalse(otp.isOpen());
        assertEquals(DraftOtp.Result.LOCKED, otp.verify("hash-ok", NOW, 5));
        assertTrue(otp.getConsumedAt() == null);
    }
}
