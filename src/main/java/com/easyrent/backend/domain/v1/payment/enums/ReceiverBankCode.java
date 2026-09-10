package com.easyrent.backend.domain.v1.payment.enums;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 수취(임대인) 은행명 → 금융결제원 3자리 기관 코드 매핑.
 *
 * <p>키는 프론트 은행 선택 목록(payContract/3rd/banks.js)의 label 문자열 그대로다 — Contract.landlordBankName 에 이 문자열이
 * 저장되므로 정확히 일치해야 한다. FE 목록이 바뀌면 여기도 같이 바꾼다.
 *
 * <p><b>⚠️ 오픈 전 필수 검증:</b> 이 표는 금결원 공표 코드 기준의 초안이다. 빅스페이먼츠가 실제로 허용하는 기관 코드표(특히 증권사·저축은행·외국계)를 받아
 * 전체를 대조 검증한 뒤 사용해야 한다. 코드가 틀리면 이체가 거절되거나 엉뚱한 기관으로 향할 수 있다. FE 목록 중 매핑이 확정되지 않은 기관(우리투자증권 등)은 의도적으로
 * 빠져 있으며, 미매핑 은행은 등록 단계에서 TRANSFER_BANK_UNSUPPORTED 로 차단된다.
 */
public enum ReceiverBankCode {
  // 은행
  WOORI("우리은행", "020"),
  SC_FIRST("SC제일은행", "023"),
  SHINHAN("신한은행", "088"),
  KB("KB국민은행", "004"),
  HANA("KEB하나은행", "081"),
  CITI("씨티은행", "027"),
  IM_BANK("IM뱅크", "031"),
  KAKAO("카카오뱅크", "090"),
  TOSS("토스뱅크", "092"),
  K_BANK("케이뱅크", "089"),
  SUHYUP("수협은행", "007"),
  NH("농협은행", "011"),
  IBK("기업은행", "003"),
  KDB("산업은행", "002"),
  MG("MG새마을금고", "045"),
  POST("우체국", "071"),
  SINHYUP("신협", "048"),
  SBI_SAVINGS("SBI저축은행", "050"),
  FOREST("산림조합", "064"),
  SAVINGS("저축은행", "050"),
  BUSAN("부산은행", "032"),
  KYONGNAM("경남은행", "039"),
  GWANGJU("광주은행", "034"),
  JEONBUK("전북은행", "037"),
  JEJU("제주은행", "035"),
  BOC("중국은행", "063"),
  HSBC("HSBC", "054"),
  ICBC("중국공상은행", "062"),
  BOA("BOA", "060"),
  DEUTSCHE("도이치", "055"),
  JPMORGAN("JP모건", "057"),
  CCB("중국건설은행", "067"),
  BNP("BNP파리바은행", "061"),

  // 증권 — 빅스 펌뱅킹의 증권사 계좌 이체 지원 여부 자체가 미확정. 지원 확인 + 코드표 대조 전에는 참고용.
  SEC_TOSS("토스증권", "271"),
  SEC_KAKAO("카카오증권", "288"),
  SEC_MIRAE("미래에셋증권", "238"),
  SEC_KIWOOM("키움증권", "264"),
  SEC_KOREAINV("한국투자증권", "243"),
  SEC_SHINHANINV("신한투자증권", "278"),
  SEC_SAMSUNG("삼성증권", "240"),
  SEC_KB("KB국민증권", "218"),
  SEC_NH("NH투자증권", "247"),
  SEC_YUANTA("유안타증권", "209"),
  SEC_DAISHIN("대신증권", "267"),
  SEC_IBK("IBK투자증권", "225"),
  SEC_HANA("하나증권", "270"),
  SEC_HANWHA("한화투자증권", "269"),
  SEC_EUGENE("유진투자증권", "280"),
  SEC_IM("iM증권", "262"),
  SEC_KYOBO("교보증권", "261"),
  SEC_MERITZ("메리츠증권", "287"),
  SEC_SK("SK증권", "266"),
  SEC_LS("LS증권", "265"),
  SEC_HYUNDAI("현대차증권", "263"),
  SEC_DB("DB금융투자", "279"),
  SEC_SHINYOUNG("신영증권", "291"),
  SEC_DAOL("다올투자증권", "227"),
  SEC_BNK("BNK투자증권", "224"),
  SEC_BOOKOOK("부국증권", "290"),
  SEC_SANGSANGIN("상상인증권", "221"),
  SEC_CAPE("케이프투자증권", "292");

  private static final Map<String, ReceiverBankCode> BY_BANK_NAME =
      Arrays.stream(values()).collect(Collectors.toMap(v -> v.bankName, Function.identity()));

  private final String bankName;
  private final String code;

  ReceiverBankCode(String bankName, String code) {
    this.bankName = bankName;
    this.code = code;
  }

  public String getBankName() {
    return bankName;
  }

  public String getCode() {
    return code;
  }

  /** 저장된 은행명(landlordBankName)으로 코드를 찾는다. 미매핑이면 empty — 호출부에서 차단/알림 처리. */
  public static Optional<String> findCode(String bankName) {
    if (bankName == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(BY_BANK_NAME.get(bankName.trim())).map(ReceiverBankCode::getCode);
  }
}
