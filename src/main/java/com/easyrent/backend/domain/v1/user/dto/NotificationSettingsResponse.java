package com.easyrent.backend.domain.v1.user.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificationSettingsResponse {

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

  @Builder
  public NotificationSettingsResponse(
      Boolean notificationPayment3days,
      Boolean notificationPayment1day,
      Boolean notificationPaymentComplete,
      Boolean notificationPaymentFail,
      Boolean notificationPaymentChange,
      Boolean notificationCouponExpire,
      Boolean notificationEvent,
      Boolean notificationAnnouncement,
      Boolean notificationMarketing) {
    this.notificationPayment3days = notificationPayment3days;
    this.notificationPayment1day = notificationPayment1day;
    this.notificationPaymentComplete = notificationPaymentComplete;
    this.notificationPaymentFail = notificationPaymentFail;
    this.notificationPaymentChange = notificationPaymentChange;
    this.notificationCouponExpire = notificationCouponExpire;
    this.notificationEvent = notificationEvent;
    this.notificationAnnouncement = notificationAnnouncement;
    this.notificationMarketing = notificationMarketing;
  }
}
