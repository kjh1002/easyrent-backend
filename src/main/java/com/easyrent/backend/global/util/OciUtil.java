package com.easyrent.backend.global.util;

import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.oracle.bmc.model.BmcException;
import com.oracle.bmc.objectstorage.ObjectStorage;
import com.oracle.bmc.objectstorage.model.CreatePreauthenticatedRequestDetails;
import com.oracle.bmc.objectstorage.model.PreauthenticatedRequest;
import com.oracle.bmc.objectstorage.requests.CreatePreauthenticatedRequestRequest;
import com.oracle.bmc.objectstorage.requests.DeleteObjectRequest;
import com.oracle.bmc.objectstorage.requests.GetNamespaceRequest;
import com.oracle.bmc.objectstorage.requests.PutObjectRequest;
import com.oracle.bmc.objectstorage.responses.CreatePreauthenticatedRequestResponse;
import com.oracle.bmc.objectstorage.responses.GetNamespaceResponse;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * OCI Object Storage - Pre-authenticated Request(PAR) 방식 업로드 URL 발급.
 *
 * <p>클라이언트가 직접 OCI에 파일을 업로드할 수 있도록 Presigned URL을 생성한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OciUtil {

  /** 계약서 업로드 허용 확장자 - 이미지 및 PDF (jpg, jpeg, png, webp, heic, pdf) */
  private static final List<String> ALLOWED_EXTENSIONS =
      Arrays.asList("jpg", "jpeg", "png", "webp", "heic", "pdf");

  private static final int PAR_EXPIRY_HOURS = 1;

  @Value("${oci.config.tenancy:}")
  private String tenancy;

  @Value("${oci.config.region:ap-chuncheon-1}")
  private String region;

  @Value("${bucket.name:}")
  private String bucketName;

  private final ObjectStorage objectStorage;

  /**
   * 계약서 업로드용 Presigned URL(PAR) 발급.
   *
   * <p>파일명 형식: contracts/{userId}/{providerId}_{yyyyMMddHHmmss}.{ext} - 버전 관리 및 관리자 조회용
   *
   * @param userId 사용자 ID (경로 구분용)
   * @param providerId 사용자 프로바이더 ID (파일명 식별용, 소셜 로그인 ID)
   * @param fileName 원본 파일명 (확장자 검증용, null 가능)
   * @return uploadUrl(PUT용), fileUrl(계약 생성 시 사용), objectName, expiresAt
   */
  public PresignedUploadResult createContractUploadUrl(
      Long userId, String providerId, String fileName) {
    if (bucketName == null || bucketName.isBlank()) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
    String extension = getFileExtension(fileName);
    if (extension != null && !ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
      throw new CustomException(ErrorCode.INVALID_FILE_TYPE);
    }
    if (extension == null) {
      extension = "png";
    }

    String safeProviderId = sanitizeForObjectName(providerId != null ? providerId : "user");
    String dateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    String objectName =
        "contracts/" + userId + "/" + safeProviderId + "_" + dateTime + "." + extension;

    return createUploadUrl(objectName, "contract-upload-");
  }

  /**
   * 빅스페이먼츠 이체확인증 업로드용 Presigned URL(PAR) 발급. 계약서 업로드와 100% 동일 패턴(비공개 버킷 + 쓰기 PAR).
   *
   * <p>파일명 형식: transfer-receipts/{paymentId}/{yyyyMMddHHmmss}.{ext}
   *
   * @param paymentId 결제 ID (경로 구분용)
   * @param fileName 원본 파일명 (확장자 검증용, null 가능)
   * @return uploadUrl(PUT용), fileUrl(Payment 에 저장), viewUrl, objectName, expiresAt
   */
  public PresignedUploadResult createReceiptUploadUrl(Long paymentId, String fileName) {
    if (bucketName == null || bucketName.isBlank()) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
    String extension = getFileExtension(fileName);
    if (extension != null && !ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
      throw new CustomException(ErrorCode.INVALID_FILE_TYPE);
    }
    if (extension == null) {
      extension = "pdf";
    }

    String dateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    String objectName = "transfer-receipts/" + paymentId + "/" + dateTime + "." + extension;

    return createUploadUrl(objectName, "receipt-upload-");
  }

  /** 지정 objectName 에 대한 쓰기 PAR + 미리보기 읽기 PAR 발급 공통 로직 (계약서/이체확인증 공용). */
  private PresignedUploadResult createUploadUrl(String objectName, String parNamePrefix) {
    String namespace = getNamespace();
    Date expiresAt = new Date(System.currentTimeMillis() + PAR_EXPIRY_HOURS * 3600 * 1000L);

    CreatePreauthenticatedRequestDetails details =
        CreatePreauthenticatedRequestDetails.builder()
            .name(parNamePrefix + UUID.randomUUID().toString().substring(0, 8))
            .bucketListingAction(PreauthenticatedRequest.BucketListingAction.Deny)
            .objectName(objectName)
            .accessType(CreatePreauthenticatedRequestDetails.AccessType.ObjectWrite)
            .timeExpires(expiresAt)
            .build();

    CreatePreauthenticatedRequestRequest request =
        CreatePreauthenticatedRequestRequest.builder()
            .namespaceName(namespace)
            .bucketName(bucketName)
            .createPreauthenticatedRequestDetails(details)
            .build();

    try {
      CreatePreauthenticatedRequestResponse response =
          objectStorage.createPreauthenticatedRequest(request);
      String accessUri = response.getPreauthenticatedRequest().getAccessUri();
      String uploadUrl = "https://objectstorage." + region + ".oraclecloud.com" + accessUri;
      String fileUrl = buildObjectUrl(namespace, objectName);
      // 업로드 직후 미리보기용 읽기 PAR 발급 (동일 객체, 비공개 버킷에서 GET 가능하도록)
      String viewUrl = createReadParForObject(namespace, objectName, expiresAt);
      return new PresignedUploadResult(uploadUrl, fileUrl, viewUrl, objectName, expiresAt);
    } catch (Exception e) {
      log.error("Failed to create OCI PAR", e);
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }

  /** 동일 객체에 대한 읽기용 PAR 생성 (미리보기/표시용) */
  private String createReadParForObject(String namespace, String objectName, Date expiresAt) {
    CreatePreauthenticatedRequestDetails details =
        CreatePreauthenticatedRequestDetails.builder()
            .name("contract-read-" + UUID.randomUUID().toString().substring(0, 8))
            .bucketListingAction(PreauthenticatedRequest.BucketListingAction.Deny)
            .objectName(objectName)
            .accessType(CreatePreauthenticatedRequestDetails.AccessType.ObjectRead)
            .timeExpires(expiresAt)
            .build();
    CreatePreauthenticatedRequestRequest request =
        CreatePreauthenticatedRequestRequest.builder()
            .namespaceName(namespace)
            .bucketName(bucketName)
            .createPreauthenticatedRequestDetails(details)
            .build();
    CreatePreauthenticatedRequestResponse response =
        objectStorage.createPreauthenticatedRequest(request);
    String accessUri = response.getPreauthenticatedRequest().getAccessUri();
    return "https://objectstorage." + region + ".oraclecloud.com" + accessUri;
  }

  private String getNamespace() {
    GetNamespaceRequest request = GetNamespaceRequest.builder().compartmentId(tenancy).build();
    GetNamespaceResponse response = objectStorage.getNamespace(request);
    return response.getValue();
  }

  private String buildObjectUrl(String namespace, String objectName) {
    String encoded = URLEncoder.encode(objectName, StandardCharsets.UTF_8).replace("+", "%20");
    return String.format(
        "https://objectstorage.%s.oraclecloud.com/n/%s/b/%s/o/%s",
        region, namespace, bucketName, encoded);
  }

  private String getFileExtension(String filename) {
    if (filename == null || !filename.contains(".")) {
      return null;
    }
    return filename.substring(filename.lastIndexOf(".") + 1);
  }

  /**
   * 서버 → OCI 직접 업로드 (PAR 없이 SDK 자격증명으로 PUT). 로그 아카이브 전용.
   *
   * <p>같은 objectName 으로 다시 올리면 덮어쓴다(멱등). 사후 변조 대조를 위해 파일의 SHA-256 을 오브젝트 메타데이터 {@code
   * opc-meta-sha256} 로 함께 저장한다.
   *
   * @param bucket 업로드 대상 버킷 (null/blank 면 기본 {@code bucket.name})
   * @param objectName 오브젝트 키
   * @param file 업로드할 로컬 파일
   * @param contentType Content-Type (예: application/gzip)
   * @return 첨부한 SHA-256 hex
   */
  public String uploadObject(String bucket, String objectName, File file, String contentType) {
    String targetBucket = (bucket == null || bucket.isBlank()) ? bucketName : bucket;
    if (targetBucket == null || targetBucket.isBlank()) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
    String namespace = getNamespace();
    String sha256 = sha256Hex(file);

    try (InputStream in = new FileInputStream(file)) {
      PutObjectRequest request =
          PutObjectRequest.builder()
              .namespaceName(namespace)
              .bucketName(targetBucket)
              .objectName(objectName)
              .contentLength(file.length())
              .contentType(contentType)
              .opcMeta(Map.of("sha256", sha256))
              .putObjectBody(in)
              .build();
      objectStorage.putObject(request);
      return sha256;
    } catch (IOException e) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }

  /** 파일 SHA-256 hex. 업로드 객체 무결성 대조용. */
  private String sha256Hex(File file) {
    try (InputStream in = new FileInputStream(file)) {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) > 0) {
        digest.update(buffer, 0, read);
      }
      StringBuilder sb = new StringBuilder(64);
      for (byte b : digest.digest()) {
        sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
      }
      return sb.toString();
    } catch (IOException | NoSuchAlgorithmException e) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }

  /** OCI object name에 사용할 수 있도록 특수문자 제거 (경로 분리자 등) */
  private String sanitizeForObjectName(String input) {
    if (input == null || input.isBlank()) {
      return "user";
    }
    return input.replaceAll("[^a-zA-Z0-9_-]", "_");
  }

  /**
   * 계약서/연장서/사업자등록증 조회용 읽기 Presigned URL(PAR) 발급.
   *
   * <p>lease/extension/business 동일 로직. fileUrl에서 namespace·bucket 추출 후 사용(임대차 업로드 시 저장된 값과 일치).
   *
   * @param contractFileUrl Contract에 저장된 OCI object URL (lease/extension/business 공통)
   * @return 읽기용 PAR URL (1시간 유효), 없으면 null
   */
  public String createContractReadUrl(String contractFileUrl) {
    return createContractReadUrl(contractFileUrl, PAR_EXPIRY_HOURS * 3600L);
  }

  /**
   * 만료시간을 지정하는 읽기 PAR 발급. 관리자 미리보기처럼 단기 노출이 필요한 경우 사용.
   *
   * @param contractFileUrl Contract에 저장된 OCI object URL
   * @param expirySeconds PAR 유효시간(초)
   * @return 읽기용 PAR URL, 없으면 null
   */
  public String createContractReadUrl(String contractFileUrl, long expirySeconds) {
    if (contractFileUrl == null || contractFileUrl.isBlank()) {
      return null;
    }
    OciUrlParts parts = parseOciObjectUrl(contractFileUrl);
    if (parts == null) {
      return null;
    }
    String ns = parts.namespace != null ? parts.namespace : getNamespace();
    String bucket = parts.bucketName != null ? parts.bucketName : bucketName;
    if (bucket == null || bucket.isBlank()) {
      return null;
    }

    Date expiresAt = new Date(System.currentTimeMillis() + expirySeconds * 1000L);

    CreatePreauthenticatedRequestDetails details =
        CreatePreauthenticatedRequestDetails.builder()
            .name("contract-read-" + UUID.randomUUID().toString().substring(0, 8))
            .bucketListingAction(PreauthenticatedRequest.BucketListingAction.Deny)
            .objectName(parts.objectName)
            .accessType(CreatePreauthenticatedRequestDetails.AccessType.ObjectRead)
            .timeExpires(expiresAt)
            .build();

    CreatePreauthenticatedRequestRequest request =
        CreatePreauthenticatedRequestRequest.builder()
            .namespaceName(ns)
            .bucketName(bucket)
            .createPreauthenticatedRequestDetails(details)
            .build();

    try {
      CreatePreauthenticatedRequestResponse response =
          objectStorage.createPreauthenticatedRequest(request);
      String accessUri = response.getPreauthenticatedRequest().getAccessUri();
      return "https://objectstorage." + region + ".oraclecloud.com" + accessUri;
    } catch (Exception e) {
      log.error("Failed to create OCI read PAR", e);
      return null;
    }
  }

  /**
   * OCI object URL 파싱 (형식: .../n/{namespace}/b/{bucket}/o/{objectName}) lease/extension/business 모두
   * 동일 형식.
   */
  /**
   * 이 서비스가 쓰는 오브젝트 스토리지의 URL 인지 검증(호스트·버킷 고정).
   *
   * <p>소유권 검사(objectName prefix)와 함께 사용 — 조작된 URL 로 타 호스트/타 버킷에 읽기 PAR 발급을 시도하는 것을 차단한다.
   * oraclecloud.com 호스트 + 이 서비스의 버킷 표기가 있는 URL 만 통과한다.
   */
  /**
   * 보존 기간 만료 파기용 오브젝트 삭제. URL 이 비어 있거나 이미 없는 파일이면 성공으로 본다.
   *
   * @return 삭제됐거나 지울 것이 없으면 true, 삭제에 실패하면 false (호출부는 파기 완료로 표시하지 않고 다음 실행에서 재시도)
   */
  public boolean deleteObject(String fileUrl) {
    if (fileUrl == null || fileUrl.isBlank()) {
      return true;
    }
    OciUrlParts parts = parseOciObjectUrl(fileUrl);
    if (parts == null || !isOwnStorageUrl(fileUrl)) {
      return false;
    }
    try {
      objectStorage.deleteObject(
          DeleteObjectRequest.builder()
              .namespaceName(parts.namespace != null ? parts.namespace : getNamespace())
              .bucketName(parts.bucketName != null ? parts.bucketName : bucketName)
              .objectName(parts.objectName)
              .build());
      return true;
    } catch (BmcException e) {
      if (e.getStatusCode() == 404) {
        return true;
      }
      log.error("Failed to delete OCI object (status={})", e.getStatusCode());
      return false;
    }
  }

  public boolean isOwnStorageUrl(String fileUrl) {
    if (fileUrl == null || fileUrl.isBlank()) {
      return false;
    }
    // 호스트 검증: https://objectstorage.<region>.oraclecloud.com/... 형태만 허용.
    // startsWith 만으로는 objectstorage.evil.com 이 통과하므로 호스트를 잘라 suffix 를 확인한다.
    int schemeEnd = "https://".length();
    int slash = fileUrl.indexOf('/', schemeEnd);
    if (slash < 0 || !fileUrl.startsWith("https://objectstorage.")) {
      return false;
    }
    String host = fileUrl.substring(schemeEnd, slash);
    if (!host.endsWith(".oraclecloud.com")) {
      return false;
    }
    OciUrlParts parts = parseOciObjectUrl(fileUrl);
    if (parts == null || parts.bucketName() == null) {
      return false;
    }
    return parts.bucketName().equals(bucketName);
  }

  private OciUrlParts parseOciObjectUrl(String fileUrl) {
    try {
      int nIdx = fileUrl.indexOf("/n/");
      int bIdx = fileUrl.indexOf("/b/");
      int oIdx = fileUrl.indexOf("/o/");
      if (nIdx < 0 || bIdx < 0 || oIdx < 0 || nIdx >= bIdx || bIdx >= oIdx) {
        return null;
      }
      String namespace = fileUrl.substring(nIdx + 3, bIdx);
      String bucketNameFromUrl = fileUrl.substring(bIdx + 3, oIdx);
      String encoded = fileUrl.substring(oIdx + 3);
      int queryIdx = encoded.indexOf('?');
      if (queryIdx >= 0) {
        encoded = encoded.substring(0, queryIdx);
      }
      String objectName = URLDecoder.decode(encoded, StandardCharsets.UTF_8);
      if (objectName.isBlank()) {
        return null;
      }
      return new OciUrlParts(namespace, bucketNameFromUrl, objectName);
    } catch (Exception e) {
      log.warn("Failed to parse OCI URL: {}", fileUrl, e);
      return null;
    }
  }

  private record OciUrlParts(String namespace, String bucketName, String objectName) {}

  /** Presigned URL 발급 결과 */
  public record PresignedUploadResult(
      String uploadUrl, String fileUrl, String viewUrl, String objectName, Date expiresAt) {}
}
