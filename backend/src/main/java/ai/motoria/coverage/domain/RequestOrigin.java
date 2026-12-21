package ai.motoria.coverage.domain;

/**
 * Where the buyer asked from (design D13): a listing, their own verification report, a report shared by link, the public
 * certification report of a listing, or «Mi Garaje». Measured separately in the backoffice.
 */
public enum RequestOrigin {
    LISTING,
    VERIFICATION_REPORT,
    SHARED_REPORT,
    CERTIFICATION_REPORT,
    MI_GARAJE
}
