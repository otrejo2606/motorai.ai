package ai.motoria.messaging.service;

/**
 * Seam of the assistant (add-whatsapp-asistente, design D7): rules first ({@link RuleIntentClassifier}); a classifier
 * backed by a language model can replace it later without touching the flows, as long as it answers the same intents.
 */
public interface IntentClassifier {

    /**
     * @param menuNumbers whether a bare number means an option of the main menu (false inside a flow, where "1" or
     *                    "2" answer the question of that step)
     */
    Classification classify(String text, boolean menuNumbers);

    /** @param code tracking code found in the text (VER-, MOT-, MOT-A-, or a listing code MOT-2587), upper case; null when there is none */
    record Classification(Intent intent, String code) {
    }
}
