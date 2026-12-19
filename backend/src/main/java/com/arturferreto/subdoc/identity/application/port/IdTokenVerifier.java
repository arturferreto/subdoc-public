package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;

public interface IdTokenVerifier {

  VerifiedIdentity verify(String idToken);
}
