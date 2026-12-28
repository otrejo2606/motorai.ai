package ai.motoria.catalog.repository;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.hibernate.grammars.hql.HqlLexer;
import org.hibernate.grammars.hql.HqlParser;
import org.hibernate.internal.util.QuotingHelper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit B5: the text typed in the DTC search is a literal inside LIKE, never a wildcard. */
class CatalogDtcCodeRepositoryLikeTest {

    @Test
    void wildcardsAndTheEscapeCharacterAreEscaped() {
        assertEquals("100\\%", CatalogDtcCodeRepository.escapeLike("100%"));
        assertEquals("P0\\_1", CatalogDtcCodeRepository.escapeLike("P0_1"));
        assertEquals("a\\\\b", CatalogDtcCodeRepository.escapeLike("a\\b"));
        assertEquals("\\%\\%\\_", CatalogDtcCodeRepository.escapeLike("%%_"));
        assertEquals("P0420", CatalogDtcCodeRepository.escapeLike("P0420"));
    }

    @Test
    void searchClauseDeclaresTheBackslashEscapeAndIsValidHql() {
        String clause = CatalogDtcCodeRepository.TEXT_CLAUSE;
        assertEquals(2, clause.split("escape '\\\\'", -1).length - 1, clause);
        assertEquals("\\", QuotingHelper.unquoteStringLiteral("'\\'"));

        HqlParser parser = new HqlParser(new CommonTokenStream(new HqlLexer(CharStreams.fromString(
                "from CatalogDtcCode where 1 = 1" + clause))));
        List<String> errors = new ArrayList<>();
        parser.removeErrorListeners();
        parser.addErrorListener(new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object symbol, int line, int position, String message,
                                    RecognitionException exception) {
                errors.add(message);
            }
        });
        parser.statement();
        assertTrue(errors.isEmpty(), errors.toString());
    }
}
