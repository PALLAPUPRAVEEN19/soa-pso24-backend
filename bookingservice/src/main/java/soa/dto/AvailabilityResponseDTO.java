package soa.dto;

import java.util.List;

public class AvailabilityResponseDTO {

    private String date;
    private List<SlotAvailabilityDTO> slots;

    public AvailabilityResponseDTO() {}

    public AvailabilityResponseDTO(String date, List<SlotAvailabilityDTO> slots) {
        this.date = date;
        this.slots = slots;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public List<SlotAvailabilityDTO> getSlots() {
        return slots;
    }

    public void setSlots(List<SlotAvailabilityDTO> slots) {
        this.slots = slots;
    }
}
