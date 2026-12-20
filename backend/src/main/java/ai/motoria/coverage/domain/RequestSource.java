package ai.motoria.coverage.domain;

/** How the request was born: the buyer asked, a credit request of the financing module, or the upgrade of an included warranty. */
public enum RequestSource {
    BUYER,
    CREDIT_APPLICATION,
    INCLUDED_UPGRADE
}
