package soa.dto;

public class SlotAvailabilityDTO {

    private String timeSlot;
    private int totalBays;
    private long booked;
    private long freeBays;
    private boolean available;

    public SlotAvailabilityDTO() {}

    public SlotAvailabilityDTO(String timeSlot, int totalBays, long booked, long freeBays, boolean available) {
        this.timeSlot = timeSlot;
        this.totalBays = totalBays;
        this.booked = booked;
        this.freeBays = freeBays;
        this.available = available;
    }

    public String getTimeSlot() {
        return timeSlot;
    }

    public void setTimeSlot(String timeSlot) {
        this.timeSlot = timeSlot;
    }

    public int getTotalBays() {
        return totalBays;
    }

    public void setTotalBays(int totalBays) {
        this.totalBays = totalBays;
    }

    public long getBooked() {
        return booked;
    }

    public void setBooked(long booked) {
        this.booked = booked;
    }

    public long getFreeBays() {
        return freeBays;
    }

    public void setFreeBays(long freeBays) {
        this.freeBays = freeBays;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }
}
