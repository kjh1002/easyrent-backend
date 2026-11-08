package com.easyrent.backend.global.alert;

/** 알림을 보낼 Discord 채널. 웹훅이 비어 있는 채널은 SYSTEM 으로 보낸다. */
public enum AlertChannel {
  SYSTEM,
  PAYMENT,
  CONTRACT
}
