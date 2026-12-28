package ai.motoria.listing.exception;

/** Error codes of the public questions of a listing (the portals translate them under errors.*). */
public final class ListingQuestionErrorCodes {

    public static final String QUESTION_NOT_FOUND = "QUESTION_NOT_FOUND";
    public static final String QUESTION_LISTING_NOT_PUBLISHED = "QUESTION_LISTING_NOT_PUBLISHED";
    public static final String QUESTION_OWN_LISTING = "QUESTION_OWN_LISTING";
    public static final String QUESTION_DAILY_LIMIT = "QUESTION_DAILY_LIMIT";
    public static final String QUESTION_NOT_SELLER = "QUESTION_NOT_SELLER";
    public static final String QUESTION_ALREADY_ANSWERED = "QUESTION_ALREADY_ANSWERED";

    private ListingQuestionErrorCodes() {
    }
}
