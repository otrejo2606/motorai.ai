package ai.motoria.garage.service;

/** Settings of «Mi Garaje» for unit tests. */
final class GarageTestSupport {

    private GarageTestSupport() {
    }

    static GarageSettings settings() {
        GarageSettings settings = new GarageSettings();
        settings.country = "CR";
        settings.maxCars = 3;
        settings.consentVersion = "2026-12";
        settings.daysBefore = 30;
        settings.batch = 50;
        settings.timeZone = "America/Costa_Rica";
        return settings;
    }
}
