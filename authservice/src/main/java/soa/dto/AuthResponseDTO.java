package soa.dto;

public class AuthResponseDTO {
    private String token;
    private String userEmail;
    private String role;
    private String fullName;

    public AuthResponseDTO() {}

    public AuthResponseDTO(String token, String userEmail, String role) {
        this.token = token;
        this.userEmail = userEmail;
        this.role = role;
    }

    public AuthResponseDTO(String token, String userEmail, String role, String fullName) {
        this.token = token;
        this.userEmail = userEmail;
        this.role = role;
        this.fullName = fullName;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
}