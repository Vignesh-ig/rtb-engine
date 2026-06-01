package com.rtb.rtb_engine.openrtb.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BidRequest {

    @NotBlank(message = "id is required (unique auction identifier)")
    @Size(max = 128, message = "id must be at most 128 characters")
    private String id;

    @NotEmpty(message = "imp array must contain at least one impression")
    @Valid
    private List<Impression> imp;

    @Valid
    private Site site;

    @Valid
    private User user;

    @Valid
    private Device device;

    @Positive(message = "tmax must be positive milliseconds")
    private Integer tmax;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Impression {
        @NotBlank(message = "imp.id is required")
        @Size(max = 64)
        private String id;

        @Valid
        private Banner banner;

        @Positive(message = "bidfloor must be positive")
        private Double bidfloor;

        @Size(max = 8)
        private String bidfloorcur;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Banner {
        @Positive
        private Integer w;

        @Positive
        private Integer h;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Site {
        @Size(max = 255)
        private String domain;

        @Size(max = 2048)
        private String page;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class User {
        @Size(max = 64)
        private String id;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Device {
        @Size(max = 512)
        private String ua;

        @Size(max = 45)
        private String ip;
    }
}
