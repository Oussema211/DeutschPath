package com.deutschpath.certificate;

import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Certificates")
class CertificateController {
  private final CertificateService certificates;
  private final CurrentUser currentUser;

  CertificateController(CertificateService certificates, CurrentUser currentUser) {
    this.certificates = certificates;
    this.currentUser = currentUser;
  }

  @GetMapping("/api/certificates")
  @Operation(summary = "My certificates")
  List<CertificateService.CertificateView> mine() {
    return certificates.mine(currentUser.id());
  }

  @GetMapping("/api/certificates/{id}")
  @Operation(summary = "One of my certificates")
  CertificateService.CertificateView one(@PathVariable UUID id) {
    return certificates.one(currentUser.id(), id);
  }

  /** Public: anyone holding the code can check that the certificate is genuine. */
  @GetMapping("/api/public/certificates/{code}")
  @Operation(summary = "Verify a certificate code (public)")
  CertificateService.Verification verify(@PathVariable String code) {
    return certificates.verify(code);
  }
}
