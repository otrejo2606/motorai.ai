package ai.motoria.garage.service;

import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.repository.GarageCarRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/** add-marketplace-accesorios: the cars of «Mi Garaje» with catalog codes and tire size, for the marketplace. */
@ApplicationScoped
public class GarageVehiclesPortAdapter implements GarageVehiclesPort {

    @Inject
    GarageCarRepository cars;

    @Override
    @Transactional
    public List<GarageVehicle> carsOf(UUID ownerId) {
        return cars.listByOwner(ownerId).stream().map(GarageVehiclesPortAdapter::view).toList();
    }

    static GarageVehicle view(GarageCar car) {
        String name = String.join(" ", java.util.stream.Stream.of(car.getBrand(), car.getModel(),
                car.getModelYear() == null ? null : String.valueOf(car.getModelYear()))
                .filter(part -> part != null && !part.isBlank()).toList());
        String title = !name.isBlank() ? name : car.getNickname() != null ? car.getNickname() : car.getPlate();
        return new GarageVehicle(car.getId(), title, car.getMakeCode(), car.getModelCode(), car.getBrand(), car.getModel(), car.getModelYear(),
                car.getPlateKey(), car.getTireSize());
    }
}
