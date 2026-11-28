package soa.service;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import soa.entity.Vehicle;
import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.repository.VehicleRepository;

@ExtendWith(MockitoExtension.class)
public class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @InjectMocks
    private VehicleService vehicleService;

    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        vehicle = new Vehicle(1L, "user@example.com", "My City", "KA-01-1234", "Honda", "City", 2022);
    }

    @Test
    void testCreateVehicle_DuplicatePlate_ThrowsBadRequest() {
        when(vehicleRepository.existsByVehicleNumberAndUserEmail("KA-01-1234", "user@example.com")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> vehicleService.createVehicle("user@example.com", vehicle));
        verify(vehicleRepository, never()).save(any(Vehicle.class));
    }

    @Test
    void testCreateVehicle_NormalizesPlateAndEmail() {
        Vehicle input = new Vehicle(null, "User@Example.com", "My City", " ka-01-1234 ", "Honda", "City", 2022);
        when(vehicleRepository.existsByVehicleNumberAndUserEmail("KA-01-1234", "user@example.com")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));

        Vehicle saved = vehicleService.createVehicle("User@Example.com ", input);

        assertEquals("user@example.com", saved.getUserEmail());
        assertEquals("KA-01-1234", saved.getVehicleNumber());
    }

    @Test
    void testCreateVehicle_Success() {
        when(vehicleRepository.save(any(Vehicle.class))).thenReturn(vehicle);

        Vehicle created = vehicleService.createVehicle("user@example.com", vehicle);

        assertNotNull(created);
        assertEquals("user@example.com", created.getUserEmail());
        verify(vehicleRepository, times(1)).save(any(Vehicle.class));
    }

    @Test
    void testCreateVehicle_MissingPlate_ThrowsBadRequest() {
        Vehicle invalid = new Vehicle();
        invalid.setVehicleName("No Plate");
        assertThrows(BadRequestException.class, () -> vehicleService.createVehicle("user@example.com", invalid));
    }

    @Test
    void testGetAllVehicles_CustomerRole_ReturnsUserVehicles() {
        when(vehicleRepository.findByUserEmailIgnoreCase("user@example.com")).thenReturn(List.of(vehicle));

        List<Vehicle> list = vehicleService.getAllVehicles("user@example.com", "CUSTOMER");

        assertEquals(1, list.size());
        verify(vehicleRepository, times(1)).findByUserEmailIgnoreCase("user@example.com");
    }

    @Test
    void testGetAllVehicles_CustomerRole_MissingEmail_ReturnsEmptyList() {
        List<Vehicle> list = vehicleService.getAllVehicles(null, "CUSTOMER");
        assertTrue(list.isEmpty());
        verify(vehicleRepository, never()).findAll();
    }

    @Test
    void testGetAllVehicles_AdminRole_ReturnsAllVehicles() {
        when(vehicleRepository.findAll()).thenReturn(List.of(vehicle));

        List<Vehicle> list = vehicleService.getAllVehicles("user@example.com", "ADMIN");

        assertEquals(1, list.size());
        verify(vehicleRepository, times(1)).findAll();
    }

    @Test
    void testGetVehicleById_Success() {
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        Vehicle found = vehicleService.getVehicleById(1L, "user@example.com", "CUSTOMER");

        assertNotNull(found);
        assertEquals("KA-01-1234", found.getVehicleNumber());
    }

    @Test
    void testGetVehicleById_Unauthorized_ThrowsNotFound() {
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        assertThrows(ResourceNotFoundException.class, () -> vehicleService.getVehicleById(1L, "other@example.com", "CUSTOMER"));
    }

    @Test
    void testDeleteVehicle_Success() {
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        vehicleService.deleteVehicle(1L, "user@example.com", "CUSTOMER");

        verify(vehicleRepository, times(1)).deleteById(1L);
    }
}
