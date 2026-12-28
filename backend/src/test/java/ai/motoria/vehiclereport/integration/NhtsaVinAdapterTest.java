package ai.motoria.vehiclereport.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * add-informe-vehiculo: the URLs of the NHTSA come only from configuration, the VIN is validated before any call and
 * every value is encoded (no SSRF, no injection in the query). No test here calls out.
 */
class NhtsaVinAdapterTest {

    private static final String VPIC = "https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues";
    private static final String RECALLS = "https://api.nhtsa.gov/recalls/recallsByVehicle";

    @Test
    void theDecodeUrlIsTheConfiguredBasePlusTheVin() {
        assertEquals(VPIC + "/1HGCM82633A004352?format=json",
                NhtsaVinAdapter.decodeUri(VPIC + "/", "1HGCM82633A004352").toString());
    }

    @Test
    void makeAndModelAreEncodedInTheRecallsUrl() {
        assertEquals(RECALLS + "?make=LAND+ROVER&model=Range+Rover%26x%3D1%2F..&modelYear=2015",
                NhtsaVinAdapter.recallsUri(RECALLS, "LAND ROVER", "Range Rover&x=1/..", 2015).toString());
    }

    @Test
    void aBaseThatIsNotAPlainHttpUrlIsRefused() {
        assertNull(NhtsaVinAdapter.checkedBase(null));
        assertNull(NhtsaVinAdapter.checkedBase(" "));
        assertNull(NhtsaVinAdapter.checkedBase("file:///etc/passwd"));
        assertNull(NhtsaVinAdapter.checkedBase("ftp://vpic.nhtsa.dot.gov/api"));
        assertNull(NhtsaVinAdapter.checkedBase("/api/vehicles"));
        assertNull(NhtsaVinAdapter.checkedBase("https://user:secret@vpic.nhtsa.dot.gov/api"));
        assertNull(NhtsaVinAdapter.checkedBase("https://vpic.nhtsa.dot.gov/api?x=1"));
        assertNull(NhtsaVinAdapter.checkedBase("https://vpic.nhtsa.dot.gov/api#frag"));
        assertNull(NhtsaVinAdapter.checkedBase("https://bad host/api"));
        assertNull(NhtsaVinAdapter.decodeUri("javascript:alert(1)", "1HGCM82633A004352"));
        assertEquals("http://localhost:9999/vpic", NhtsaVinAdapter.checkedBase("http://localhost:9999/vpic/"));
    }

    @Test
    void aValueThatIsNotAValidVinIsNeverSent() {
        // The base points nowhere: a call would fail, and FAILED is not what comes back.
        NhtsaVinAdapter adapter = new NhtsaVinAdapter(new ObjectMapper(), "http://127.0.0.1:1/vpic",
                "http://127.0.0.1:1/recalls", Duration.ofMillis(200));
        assertEquals(VinData.DecodeOutcome.NO_DATA, adapter.lookup("../../etc/passwd").decodeOutcome());
        assertEquals(VinData.DecodeOutcome.NO_DATA, adapter.lookup("JTDBR32E720123456").decodeOutcome());
        assertEquals(VinData.DecodeOutcome.NO_DATA, adapter.lookup(null).decodeOutcome());
    }

    @Test
    void anUnreachableOrMisconfiguredServiceIsAFailureNotAnException() {
        NhtsaVinAdapter unreachable = new NhtsaVinAdapter(new ObjectMapper(), "http://127.0.0.1:1/vpic",
                "http://127.0.0.1:1/recalls", Duration.ofMillis(300));
        assertEquals(VinData.DecodeOutcome.FAILED, unreachable.lookup("1HGCM82633A004352").decodeOutcome());
        NhtsaVinAdapter misconfigured = new NhtsaVinAdapter(new ObjectMapper(), "not a url", RECALLS,
                Duration.ofMillis(300));
        assertEquals(VinData.DecodeOutcome.FAILED, misconfigured.lookup("1HGCM82633A004352").decodeOutcome());
    }

    @Test
    void theDemoProviderOnlyKnowsItsExampleAndMarksItAsDemo() {
        DemoVinAdapter demo = new DemoVinAdapter();
        assertEquals("DEMO", demo.name());
        VinData sample = demo.lookup(DemoVinAdapter.SAMPLE_VIN);
        assertEquals(VinData.DecodeOutcome.DECODED, sample.decodeOutcome());
        assertEquals(1, sample.recalls().size());
        assertEquals("DEMO-0001", sample.recalls().get(0).campaignNumber());
        assertEquals(VinData.DecodeOutcome.NO_DATA, demo.lookup("1M8GDM9AXKP042788").decodeOutcome());
    }
}
