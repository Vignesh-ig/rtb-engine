package com.rtb.rtb_engine.openrtb.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BidResponse {

    private String id;
    private List<SeatBid> seatbid;
    private String cur;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SeatBid {
        private List<Bid> bid;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Bid {
        private String id;
        private String impid;
        private String adid;
        private String crid;
        private String adm;
        private Double price;
        private Integer w;
        private Integer h;
    }
}
