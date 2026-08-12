package com.easyrent.backend.domain.v1.user.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificationSettingsRequest {

  @JsonProperty("notification_payment_3days")
  private Boolean notificationPayment3days;

  @JsonProperty("notification_payment_1day")
  private Boolean notificationPayment1day;

  @JsonProperty("notification_payment_complete")
  private Boolean notificationPaymentComplete;

  @JsonProperty("notification_payment_fail")
  private Boolean notificationPaymentFail;

  @JsonProperty("notification_payment_change")
  private Boolean notificationPaymentChange;

  @JsonProperty("notification_coupon_expire")
  private Boolean notificationCouponExpire;

  @JsonProperty("notification_event")
  private Boolean notificationEvent;

  @JsonProperty("notification_announcement")
  private Boolean notificationAnnouncement;

  @JsonProperty("notification_marketing")
  private Boolean notificationMarketing;
}
