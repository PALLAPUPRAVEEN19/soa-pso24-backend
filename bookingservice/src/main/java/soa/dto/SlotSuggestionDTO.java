package soa.dto;

public class SlotSuggestionDTO {

    private String date;
    private String timeSlot;
    private long freeBays;

    public SlotSuggestionDTO() {}

    public SlotSuggestionDTO(String date, String timeSlot, long freeBays) {
        this.date = date;
        this.timeSlot = timeSlot;
        this.freeBays = freeBays;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getTimeSlot() {
        return timeSlot;
    }

    public void setTimeSlot(String timeSlot) {
        this.timeSlot = timeSlot;
    }

    public long getFreeBays() {
        return freeBays;
    }

    public void setFreeBays(long freeBays) {
        this.freeBays = freeBays;
    }
}
