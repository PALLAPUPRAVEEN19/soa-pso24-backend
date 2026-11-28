package soa.dto;

public class TechnicianInfoDTO {

    private Long id;
    private String email;
    private String fullName;
    private String experience;

    public TechnicianInfoDTO() {}

    public TechnicianInfoDTO(Long id, String email, String fullName, String experience) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.experience = experience;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getExperience() {
        return experience;
    }

    public void setExperience(String experience) {
        this.experience = experience;
    }
}
