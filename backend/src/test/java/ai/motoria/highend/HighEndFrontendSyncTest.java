package ai.motoria.highend;

import ai.motoria.highend.domain.AdvisorRequestStatus;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.DocumentKind;
import ai.motoria.highend.domain.DocumentStatus;
import ai.motoria.highend.domain.ReservationStatus;
import ai.motoria.highend.domain.RestorationLevel;
import ai.motoria.highend.domain.SegmentReason;
import ai.motoria.listing.service.ListingShowcaseService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The value lists of frontend/packages/api/src/highEnd.ts follow the enums of the high-end module. */
class HighEndFrontendSyncTest {

    private static final Path SOURCE = Path.of("..", "frontend", "packages", "api", "src", "highEnd.ts");

    @Test
    void theListsOfThePortalsMatchTheEnums() throws IOException {
        Map<String, Class<? extends Enum<?>>> pairs = new LinkedHashMap<>();
        pairs.put("SHOWCASE_SEGMENTS", ListingShowcaseService.Segment.class);
        pairs.put("SHOWCASE_TYPES", ListingShowcaseService.ShowcaseType.class);
        pairs.put("RESTORATION_LEVELS", RestorationLevel.class);
        pairs.put("COLLECTION_STATUSES", CollectionStatus.class);
        pairs.put("SEGMENT_REASONS", SegmentReason.class);
        pairs.put("COLLECTION_DOCUMENT_KINDS", DocumentKind.class);
        pairs.put("COLLECTION_DOCUMENT_STATUSES", DocumentStatus.class);
        pairs.put("RESERVATION_STATUSES", ReservationStatus.class);
        pairs.put("ADVISOR_REQUEST_STATUSES", AdvisorRequestStatus.class);
        String source = Files.readString(SOURCE, StandardCharsets.UTF_8);
        StringBuilder differences = new StringBuilder();
        pairs.forEach((name, type) -> {
            Matcher list = Pattern.compile("export const " + name + " = \\[(.*?)\\] as const", Pattern.DOTALL).matcher(source);
            assertTrue(list.find(), "highEnd.ts must declare " + name);
            Set<String> portal = new TreeSet<>();
            Matcher value = Pattern.compile("'([A-Z0-9_]+)'").matcher(list.group(1));
            while (value.find()) {
                portal.add(value.group(1));
            }
            Set<String> backend = Arrays.stream(type.getEnumConstants()).map(Enum::name)
                    .collect(Collectors.toCollection(TreeSet::new));
            if (!portal.equals(backend)) {
                differences.append('\n').append(name).append(" portal=").append(portal).append(" backend=").append(backend);
            }
        });
        assertEquals("", differences.toString(), "lists out of sync");
    }
}
