package ai.motoria.promotion.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * What the worker draws (add-videos-redes): the scenes of a video, in order, as the HTML template of the worker reads
 * them. Stored as JSON on {@link SocialVideo}. Titles may contain {@code <em>} (fixed texts written by Motoria); every
 * other text is escaped by the template.
 *
 * @param tag  label at the top right of every scene
 * @param post suggested text of the publication, without the hashtags of each network
 * @param tags hashtags without the network specific ones
 */
public record VideoSpec(String tag, String post, List<String> tags, List<Scene> scenes) {

    public VideoSpec {
        scenes = List.copyOf(Objects.requireNonNull(scenes));
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    /**
     * One scene. {@code say} is what the voice says; {@code caption} is the subtitle. {@code photoMediaId} points to
     * the public copy of a listing photo, which the worker downloads through the backend.
     */
    public record Scene(String type, double duration, String avatar, boolean wave, String tag, String title,
                        String caption, String say, UUID photoMediaId, String name, String price, String meta,
                        String badge, List<Item> items, String url, String note) {

        public Scene withText(String newSay, String newCaption) {
            return new Scene(type, duration, avatar, wave, tag, title, newCaption, newSay, photoMediaId, name, price,
                    meta, badge, items, url, note);
        }
    }

    public record Item(String text, String note) {
    }

    public VideoSpec withScene(int index, Scene scene) {
        List<Scene> copy = new ArrayList<>(scenes);
        copy.set(index, scene);
        return new VideoSpec(tag, post, tags, copy);
    }
}
