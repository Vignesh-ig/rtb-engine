package com.rtb.rtb_engine.openrtb.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BidRequest {

    private String id;
    private List<Impression> imp;
    private Site site;
    private User user;
    private Device device;
    private Integer tmax;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Impression {
        private String id;
        private Banner banner;
        private Double bidfloor;
        private String bidfloorcur;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Banner {
        private Integer w;
        private Integer h;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Site {
        private String domain;
        private String page;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class User {
        private String id;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Device {
        private String ua;
        private String ip;
    }
}
