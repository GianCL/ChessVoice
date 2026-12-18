package com.chessvoice.app.core.updater

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PSSParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.jar.JarFile

sealed interface ApkSignatureVerificationResult {
    data class Verified(
        val scheme: String,
        val signerCertSha256: Set<String>
    ) : ApkSignatureVerificationResult

    data class Invalid(val reason: String) : ApkSignatureVerificationResult
}

/**
 * Verificador criptográfico real de firmas APK (APK Signature Scheme v2 y v3, con respaldo
 * verificado JAR v1 únicamente cuando no existe bloque de firma APK v2/v3).
 *
 * A diferencia de una simple extracción del certificado, valida criptográficamente:
 * 1. Estructura ZIP (EOCD, Central Directory y bloque "APK Sig Block 42") sin manipulación.
 * 2. Firma digital RSA/ECDSA/DSA sobre `signedData` con la clave pública del firmante.
 * 3. Vinculación exacta entre `publicKey` y el certificado X.509 leaf (`cert.publicKey.encoded`).
 * 4. Coherencia estricta entre los algoritmos declarados en `signatures` y en `signedData.digests`.
 * 5. Integridad completa del archivo APK mediante el resumen por bloques de 1 MiB (SHA-256 / SHA-512)
 *    sobre las tres secciones protegidas: contenido ZIP previo al bloque de firma, Central Directory
 *    y EOCD con el desplazamiento del Central Directory ajustado al inicio del bloque de firma.
 * 6. Protección contra eliminación (stripping) de firma v3 (`0xbeeff00d`) y contra degradación v2->v1.
 *
 * Resuelve de forma criptográficamente íntegra el bug histórico de Android 8 (v2-only en
 * `getPackageArchiveInfo`) y Android 9 (API 28, `signingInfo == null`).
 */
object ApkSignatureInspector {

    private const val ZIP_EOCD_SIG = 0x06054b50
    private const val APK_SIG_BLOCK_MAGIC_LO = 0x20676953204b5041L // "APK Sig "
    private const val APK_SIG_BLOCK_MAGIC_HI = 0x3234206b636f6c42L // "Block 42"
    private const val APK_SIGNATURE_SCHEME_V2_ID = 0x7109871a
    private const val APK_SIGNATURE_SCHEME_V3_ID = 0xf05368c0.toInt()
    private const val STRIPPING_PROTECTION_ATTR_ID = 0xbeeff00d.toInt()

    private const val CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MiB (especificación oficial AOSP v2/v3)
    private const val MAX_SIGNING_BLOCK_BYTES = 16L * 1024L * 1024L

    // Signature algorithm IDs (AOSP APK Signature Scheme v2/v3)
    private const val SIG_RSA_PSS_WITH_SHA256 = 0x0101
    private const val SIG_RSA_PSS_WITH_SHA512 = 0x0102
    private const val SIG_RSA_PKCS1_V1_5_WITH_SHA256 = 0x0103
    private const val SIG_RSA_PKCS1_V1_5_WITH_SHA512 = 0x0104
    private const val SIG_ECDSA_WITH_SHA256 = 0x0201
    private const val SIG_ECDSA_WITH_SHA512 = 0x0202
    private const val SIG_DSA_WITH_SHA256 = 0x0301

    private enum class ContentDigestAlg(val jcaName: String, val digestBytes: Int) {
        CHUNKED_SHA256("SHA-256", 32),
        CHUNKED_SHA512("SHA-512", 64)
    }

    private data class SigAlgSpec(
        val id: Int,
        val keyAlg: String,
        val jcaSigAlg: String,
        val pssSpec: PSSParameterSpec?,
        val contentDigestAlg: ContentDigestAlg
    )

    private val SUPPORTED_SIG_ALGS: Map<Int, SigAlgSpec> = mapOf(
        SIG_RSA_PSS_WITH_SHA256 to SigAlgSpec(
            id = SIG_RSA_PSS_WITH_SHA256,
            keyAlg = "RSA",
            jcaSigAlg = "SHA256withRSA/PSS",
            pssSpec = PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1),
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA256
        ),
        SIG_RSA_PSS_WITH_SHA512 to SigAlgSpec(
            id = SIG_RSA_PSS_WITH_SHA512,
            keyAlg = "RSA",
            jcaSigAlg = "SHA512withRSA/PSS",
            pssSpec = PSSParameterSpec("SHA-512", "MGF1", MGF1ParameterSpec.SHA512, 64, 1),
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA512
        ),
        SIG_RSA_PKCS1_V1_5_WITH_SHA256 to SigAlgSpec(
            id = SIG_RSA_PKCS1_V1_5_WITH_SHA256,
            keyAlg = "RSA",
            jcaSigAlg = "SHA256withRSA",
            pssSpec = null,
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA256
        ),
        SIG_RSA_PKCS1_V1_5_WITH_SHA512 to SigAlgSpec(
            id = SIG_RSA_PKCS1_V1_5_WITH_SHA512,
            keyAlg = "RSA",
            jcaSigAlg = "SHA512withRSA",
            pssSpec = null,
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA512
        ),
        SIG_ECDSA_WITH_SHA256 to SigAlgSpec(
            id = SIG_ECDSA_WITH_SHA256,
            keyAlg = "EC",
            jcaSigAlg = "SHA256withECDSA",
            pssSpec = null,
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA256
        ),
        SIG_ECDSA_WITH_SHA512 to SigAlgSpec(
            id = SIG_ECDSA_WITH_SHA512,
            keyAlg = "EC",
            jcaSigAlg = "SHA512withECDSA",
            pssSpec = null,
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA512
        ),
        SIG_DSA_WITH_SHA256 to SigAlgSpec(
            id = SIG_DSA_WITH_SHA256,
            keyAlg = "DSA",
            jcaSigAlg = "SHA256withDSA",
            pssSpec = null,
            contentDigestAlg = ContentDigestAlg.CHUNKED_SHA256
        )
    )

    private data class ZipSections(
        val fileLength: Long,
        val signingBlockOffset: Long,
        val centralDirOffset: Long,
        val eocdOffset: Long,
        val eocdBytes: ByteArray
    )

    /**
     * Devuelve el conjunto de huellas SHA-256 de los certificados firmantes ÚNICAMENTE si la
     * verificación criptográfica completa del APK resulta válida. Si falla cualquier comprobación,
     * devuelve un conjunto vacío.
     */
    fun extractSignerCertSha256(apkFile: File): Set<String> = when (val res = verifyApkSignature(apkFile)) {
        is ApkSignatureVerificationResult.Verified -> res.signerCertSha256
        is ApkSignatureVerificationResult.Invalid -> emptySet()
    }

    /**
     * Ejecuta la verificación criptográfica completa del APK y devuelve el resultado detallado.
     */
    fun verifyApkSignature(apkFile: File, runtimeSdkInt: Int = 28): ApkSignatureVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < 64L) {
            return ApkSignatureVerificationResult.Invalid("Archivo APK inexistente o demasiado pequeño.")
        }

        return try {
            RandomAccessFile(apkFile, "r").use { raf ->
                val fileLen = raf.length()
                val maxSearch = minOf(fileLen, 65_557L).toInt()
                val tail = ByteArray(maxSearch)
                raf.seek(fileLen - maxSearch)
                raf.readFully(tail)

                val eocdPosInTail = findEocdOffset(tail)
                    ?: return ApkSignatureVerificationResult.Invalid("No se encontró el bloque ZIP EOCD válido.")

                val eocdOffset = (fileLen - maxSearch) + eocdPosInTail
                val eocdBytes = tail.copyOfRange(eocdPosInTail, tail.size)
                val eocdBuf = ByteBuffer.wrap(eocdBytes).order(ByteOrder.LITTLE_ENDIAN)

                val cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
                val cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL
                if (cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
                    return ApkSignatureVerificationResult.Invalid("APK en formato ZIP64 no soportado.")
                }
                if (cdOffset + cdSize != eocdOffset) {
                    return ApkSignatureVerificationResult.Invalid(
                        "Estructura ZIP inconsistente: Central Directory no coincide con EOCD."
                    )
                }

                // Verificar si existe bloque "APK Sig Block 42" inmediatamente antes del Central Directory
                val hasApkSigBlock = if (cdOffset >= 32L) {
                    val footer = ByteArray(24)
                    raf.seek(cdOffset - 24L)
                    raf.readFully(footer)
                    val footerBuf = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN)
                    val magicLo = footerBuf.getLong(8)
                    val magicHi = footerBuf.getLong(16)
                    magicLo == APK_SIG_BLOCK_MAGIC_LO && magicHi == APK_SIG_BLOCK_MAGIC_HI
                } else {
                    false
                }

                if (!hasApkSigBlock) {
                    // Solo si NO existe bloque de firma v2/v3 se permite verificación JAR v1 estricta.
                    return verifyJarV1Complete(apkFile)
                }

                val footer = ByteArray(24)
                raf.seek(cdOffset - 24L)
                raf.readFully(footer)
                val footerBuf = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN)
                val sizeOfBlockFooter = footerBuf.getLong(0)
                val totalSize = sizeOfBlockFooter + 8L
                if (totalSize < 32L || totalSize > cdOffset || totalSize > MAX_SIGNING_BLOCK_BYTES) {
                    return ApkSignatureVerificationResult.Invalid("Tamaño de APK Signing Block fuera de límites.")
                }

                val signingBlockOffset = cdOffset - totalSize
                val blockBytes = ByteArray(totalSize.toInt())
                raf.seek(signingBlockOffset)
                raf.readFully(blockBytes)

                val buf = ByteBuffer.wrap(blockBytes).order(ByteOrder.LITTLE_ENDIAN)
                val sizeOfBlockHeader = buf.getLong()
                if (sizeOfBlockHeader != sizeOfBlockFooter) {
                    return ApkSignatureVerificationResult.Invalid("Cabecera y pie del APK Signing Block no coinciden.")
                }

                val pairsLimit = blockBytes.size - 24
                var v2Block: ByteArray? = null
                var v3Block: ByteArray? = null

                while (buf.position() + 12 <= pairsLimit) {
                    val pairLen = buf.getLong()
                    if (pairLen < 4L || pairLen > (pairsLimit - buf.position())) {
                        return ApkSignatureVerificationResult.Invalid("Par ID-valor corrupto en APK Signing Block.")
                    }
                    val id = buf.getInt()
                    val valueLen = (pairLen - 4L).toInt()
                    val valueBytes = ByteArray(valueLen)
                    buf.get(valueBytes)
                    when (id) {
                        APK_SIGNATURE_SCHEME_V2_ID -> v2Block = valueBytes
                        APK_SIGNATURE_SCHEME_V3_ID -> v3Block = valueBytes
                    }
                }

                val sections = ZipSections(
                    fileLength = fileLen,
                    signingBlockOffset = signingBlockOffset,
                    centralDirOffset = cdOffset,
                    eocdOffset = eocdOffset,
                    eocdBytes = eocdBytes
                )

                // Si existe v3 y el runtime soporta v3 (API 28+), verificar v3; si no, verificar v2.
                if (v3Block != null && runtimeSdkInt >= 28) {
                    return verifySchemeBlock(
                        raf = raf,
                        sections = sections,
                        schemeBytes = v3Block,
                        isV3 = true,
                        runtimeSdkInt = runtimeSdkInt
                    )
                }

                if (v2Block != null) {
                    return verifySchemeBlock(
                        raf = raf,
                        sections = sections,
                        schemeBytes = v2Block,
                        isV3 = false,
                        runtimeSdkInt = runtimeSdkInt
                    )
                }

                ApkSignatureVerificationResult.Invalid(
                    "El APK Signing Block no contiene un bloque de firma v2 ni v3 reconocible."
                )
            }
        } catch (t: Throwable) {
            ApkSignatureVerificationResult.Invalid(
                "Error criptográfico al verificar el APK: ${t.message ?: t.javaClass.simpleName}"
            )
        }
    }

    private fun verifySchemeBlock(
        raf: RandomAccessFile,
        sections: ZipSections,
        schemeBytes: ByteArray,
        isV3: Boolean,
        runtimeSdkInt: Int
    ): ApkSignatureVerificationResult {
        val outer = ByteBuffer.wrap(schemeBytes).order(ByteOrder.LITTLE_ENDIAN)
        val signersSeq = readLengthPrefixedSlice(outer)
            ?: return ApkSignatureVerificationResult.Invalid("Lista de firmantes corrupta.")

        val verifiedCertDigests = LinkedHashSet<String>()
        val expectedContentDigests = LinkedHashMap<ContentDigestAlg, ByteArray>()
        val certFactory = CertificateFactory.getInstance("X.509")
        val sha256 = MessageDigest.getInstance("SHA-256")
        var processedSigners = 0

        while (signersSeq.hasRemaining()) {
            val signer = readLengthPrefixedSlice(signersSeq)
                ?: return ApkSignatureVerificationResult.Invalid("Bloque de firmante truncado.")

            val signedDataBytes = readLengthPrefixedByteArray(signer)
                ?: return ApkSignatureVerificationResult.Invalid("Campo signedData corrupto.")

            val signerMinSdk: Int
            val signerMaxSdk: Int
            if (isV3) {
                if (signer.remaining() < 8) {
                    return ApkSignatureVerificationResult.Invalid("Metadatos SDK de firma v3 truncados.")
                }
                signerMinSdk = signer.getInt()
                signerMaxSdk = signer.getInt()
                if (runtimeSdkInt < signerMinSdk || runtimeSdkInt > signerMaxSdk) {
                    // Firmante v3 fuera del rango SDK de este dispositivo
                    continue
                }
            } else {
                signerMinSdk = 0
                signerMaxSdk = Int.MAX_VALUE
            }

            val signaturesSeq = readLengthPrefixedSlice(signer)
                ?: return ApkSignatureVerificationResult.Invalid("Campo signatures corrupto.")
            val publicKeyBytes = readLengthPrefixedByteArray(signer)
                ?: return ApkSignatureVerificationResult.Invalid("Clave pública del firmante ausente.")
            if (publicKeyBytes.isEmpty()) {
                return ApkSignatureVerificationResult.Invalid("Clave pública del firmante vacía.")
            }

            val sigAlgOrder = ArrayList<Int>()
            val supportedSigs = ArrayList<Pair<SigAlgSpec, ByteArray>>()
            while (signaturesSeq.hasRemaining()) {
                val sigEntry = readLengthPrefixedSlice(signaturesSeq)
                    ?: return ApkSignatureVerificationResult.Invalid("Entrada de firma truncada.")
                if (sigEntry.remaining() < 4) {
                    return ApkSignatureVerificationResult.Invalid("ID de algoritmo de firma ausente.")
                }
                val sigAlgId = sigEntry.getInt()
                val sigBytes = readLengthPrefixedByteArray(sigEntry)
                    ?: return ApkSignatureVerificationResult.Invalid("Bytes de firma ausentes.")
                sigAlgOrder.add(sigAlgId)
                SUPPORTED_SIG_ALGS[sigAlgId]?.let { spec ->
                    supportedSigs.add(spec to sigBytes)
                }
            }

            if (supportedSigs.isEmpty()) {
                return ApkSignatureVerificationResult.Invalid(
                    "No se encontró ningún algoritmo de firma digital soportado en el APK."
                )
            }

            // 1. Verificar CADA firma criptográfica soportada sobre signedDataBytes usando publicKeyBytes
            val verifiedDigestAlgsForSigner = LinkedHashSet<Int>()
            for ((spec, sigBytes) in supportedSigs) {
                val pubKey = KeyFactory.getInstance(spec.keyAlg)
                    .generatePublic(X509EncodedKeySpec(publicKeyBytes))
                val verifier = Signature.getInstance(spec.jcaSigAlg)
                if (spec.pssSpec != null) {
                    verifier.setParameter(spec.pssSpec)
                }
                verifier.initVerify(pubKey)
                verifier.update(signedDataBytes)
                if (!verifier.verify(sigBytes)) {
                    return ApkSignatureVerificationResult.Invalid(
                        "Firma criptográfica inválida para algoritmo 0x${spec.id.toString(16)}."
                    )
                }
                verifiedDigestAlgsForSigner.add(spec.id)
            }

            // 2. Parsear signedData: digests, certificates, (v3: min/maxSdk), additionalAttributes
            val signedDataBuf = ByteBuffer.wrap(signedDataBytes).order(ByteOrder.LITTLE_ENDIAN)
            val digestsSeq = readLengthPrefixedSlice(signedDataBuf)
                ?: return ApkSignatureVerificationResult.Invalid("Lista de digests ausente en signedData.")
            val certsSeq = readLengthPrefixedSlice(signedDataBuf)
                ?: return ApkSignatureVerificationResult.Invalid("Lista de certificados ausente en signedData.")

            if (isV3) {
                if (signedDataBuf.remaining() < 8) {
                    return ApkSignatureVerificationResult.Invalid("Rango SDK ausente en signedData v3.")
                }
                val sdMinSdk = signedDataBuf.getInt()
                val sdMaxSdk = signedDataBuf.getInt()
                if (sdMinSdk != signerMinSdk || sdMaxSdk != signerMaxSdk) {
                    return ApkSignatureVerificationResult.Invalid(
                        "Inconsistencia de rango SDK entre firmante y signedData v3."
                    )
                }
            }

            val attrsSeq = readLengthPrefixedSlice(signedDataBuf)
                ?: return ApkSignatureVerificationResult.Invalid("Atributos adicionales ausentes en signedData.")

            // Protección anti-stripping v3 en bloque v2 (especificación oficial AOSP)
            if (!isV3) {
                while (attrsSeq.hasRemaining()) {
                    val attr = readLengthPrefixedSlice(attrsSeq) ?: break
                    if (attr.remaining() >= 4) {
                        val attrId = attr.getInt()
                        if (attrId == STRIPPING_PROTECTION_ATTR_ID && runtimeSdkInt >= 28 && attr.remaining() >= 4) {
                            val protectedSchemeId = attr.getInt()
                            if (protectedSchemeId == APK_SIGNATURE_SCHEME_V3_ID) {
                                return ApkSignatureVerificationResult.Invalid(
                                    "Protección anti-stripping: el APK exige firma v3 pero falta el bloque v3."
                                )
                            }
                        }
                    }
                }
            }

            // 3. Verificar correspondencia exacta de algoritmos entre signatures y signedData.digests
            val digestAlgOrder = ArrayList<Int>()
            val digestsBySigAlg = LinkedHashMap<Int, ByteArray>()
            while (digestsSeq.hasRemaining()) {
                val digestEntry = readLengthPrefixedSlice(digestsSeq)
                    ?: return ApkSignatureVerificationResult.Invalid("Entrada de digest corrupta.")
                if (digestEntry.remaining() < 4) {
                    return ApkSignatureVerificationResult.Invalid("ID de algoritmo de digest ausente.")
                }
                val algId = digestEntry.getInt()
                val digestBytes = readLengthPrefixedByteArray(digestEntry)
                    ?: return ApkSignatureVerificationResult.Invalid("Bytes de digest ausentes.")
                digestAlgOrder.add(algId)
                digestsBySigAlg[algId] = digestBytes
            }

            if (digestAlgOrder != sigAlgOrder) {
                return ApkSignatureVerificationResult.Invalid(
                    "Los algoritmos de digest no coinciden con los algoritmos de firma."
                )
            }

            // Registrar los resúmenes de contenido a verificar contra los bytes reales del APK
            for (algId in verifiedDigestAlgsForSigner) {
                val spec = SUPPORTED_SIG_ALGS[algId] ?: continue
                val expectedDigest = digestsBySigAlg[algId]
                    ?: return ApkSignatureVerificationResult.Invalid("Falta el digest para el algoritmo verificado.")
                val existing = expectedContentDigests[spec.contentDigestAlg]
                if (existing != null && !MessageDigest.isEqual(existing, expectedDigest)) {
                    return ApkSignatureVerificationResult.Invalid("Digests contradictorios entre firmantes.")
                }
                expectedContentDigests[spec.contentDigestAlg] = expectedDigest
            }

            // 4. Parsear certificado X.509 leaf y comprobar que su clave pública coincide con publicKeyBytes
            val leafCertBytes = readLengthPrefixedByteArray(certsSeq)
                ?: return ApkSignatureVerificationResult.Invalid("Certificado X.509 del firmante ausente.")
            val x509 = certFactory.generateCertificate(ByteArrayInputStream(leafCertBytes)) as? X509Certificate
                ?: return ApkSignatureVerificationResult.Invalid("El certificado del firmante no es un X.509 válido.")

            if (!MessageDigest.isEqual(x509.publicKey.encoded, publicKeyBytes)) {
                return ApkSignatureVerificationResult.Invalid(
                    "La clave pública del certificado X.509 no coincide con la clave que firmó el APK."
                )
            }

            sha256.reset()
            verifiedCertDigests.add(sha256.digest(leafCertBytes).joinToString("") { "%02x".format(it) })
            processedSigners++
        }

        if (processedSigners == 0 || verifiedCertDigests.isEmpty() || expectedContentDigests.isEmpty()) {
            return ApkSignatureVerificationResult.Invalid("No se verificó ningún firmante válido.")
        }

        // 5. Verificar criptográficamente el contenido COMPLETO del archivo APK contra cada digest esperado
        for ((alg, expectedDigest) in expectedContentDigests) {
            val computedDigest = computeApkContentDigest(raf, sections, alg)
            if (!MessageDigest.isEqual(computedDigest, expectedDigest)) {
                return ApkSignatureVerificationResult.Invalid(
                    "Integridad criptográfica fallida (${alg.jcaName}): el contenido del APK fue alterado tras la firma."
                )
            }
        }

        val schemeName = if (isV3) "APK Signature Scheme v3" else "APK Signature Scheme v2"
        return ApkSignatureVerificationResult.Verified(
            scheme = schemeName,
            signerCertSha256 = verifiedCertDigests
        )
    }

    /**
     * Calcula el resumen oficial de APK Signature Scheme v2/v3 por bloques de 1 MiB sobre:
     * 1) Contenido ZIP `[0 .. signingBlockOffset)`
     * 2) Central Directory `[centralDirOffset .. eocdOffset)`
     * 3) EOCD `[eocdOffset .. fileLength)` con el campo `cdOffset` parcheado a `signingBlockOffset`.
     */
    private fun computeApkContentDigest(
        raf: RandomAccessFile,
        sections: ZipSections,
        alg: ContentDigestAlg
    ): ByteArray {
        val sec1Len = sections.signingBlockOffset
        val sec2Len = sections.eocdOffset - sections.centralDirOffset
        val patchedEocd = sections.eocdBytes.copyOf()
        ByteBuffer.wrap(patchedEocd).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(16, sections.signingBlockOffset.toInt())
        val sec3Len = patchedEocd.size.toLong()

        val totalChunksLong = chunkCount(sec1Len) + chunkCount(sec2Len) + chunkCount(sec3Len)
        require(totalChunksLong <= Int.MAX_VALUE) { "Demasiados bloques en el APK" }
        val totalChunks = totalChunksLong.toInt()

        val topLevelInput = ByteArray(5 + totalChunks * alg.digestBytes)
        topLevelInput[0] = 0x5a
        putInt32Le(topLevelInput, 1, totalChunks)

        val chunkMd = MessageDigest.getInstance(alg.jcaName)
        val chunkHeader = ByteArray(5).apply { this[0] = 0xa5.toByte() }
        val ioBuf = ByteArray(64 * 1024)
        var chunkIndex = 0

        fun hashFileRange(startOffset: Long, length: Long) {
            var remaining = length
            var cursor = startOffset
            while (remaining > 0L) {
                val chunkLen = minOf(remaining, CHUNK_SIZE_BYTES.toLong()).toInt()
                putInt32Le(chunkHeader, 1, chunkLen)
                chunkMd.reset()
                chunkMd.update(chunkHeader)

                raf.seek(cursor)
                var leftInChunk = chunkLen
                while (leftInChunk > 0) {
                    val toRead = minOf(leftInChunk, ioBuf.size)
                    raf.readFully(ioBuf, 0, toRead)
                    chunkMd.update(ioBuf, 0, toRead)
                    leftInChunk -= toRead
                }

                val digest = chunkMd.digest()
                System.arraycopy(digest, 0, topLevelInput, 5 + chunkIndex * alg.digestBytes, alg.digestBytes)
                chunkIndex++
                cursor += chunkLen
                remaining -= chunkLen
            }
        }

        fun hashByteArray(data: ByteArray) {
            var offset = 0
            while (offset < data.size) {
                val chunkLen = minOf(data.size - offset, CHUNK_SIZE_BYTES)
                putInt32Le(chunkHeader, 1, chunkLen)
                chunkMd.reset()
                chunkMd.update(chunkHeader)
                chunkMd.update(data, offset, chunkLen)
                val digest = chunkMd.digest()
                System.arraycopy(digest, 0, topLevelInput, 5 + chunkIndex * alg.digestBytes, alg.digestBytes)
                chunkIndex++
                offset += chunkLen
            }
        }

        hashFileRange(0L, sec1Len)
        hashFileRange(sections.centralDirOffset, sec2Len)
        hashByteArray(patchedEocd)

        chunkMd.reset()
        return chunkMd.digest(topLevelInput)
    }

    private fun chunkCount(length: Long): Long {
        if (length <= 0L) return 0L
        return (length + CHUNK_SIZE_BYTES - 1L) / CHUNK_SIZE_BYTES
    }

    private fun putInt32Le(dest: ByteArray, offset: Int, value: Int) {
        dest[offset] = (value and 0xFF).toByte()
        dest[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dest[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dest[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun readLengthPrefixedSlice(buf: ByteBuffer): ByteBuffer? {
        if (buf.remaining() < 4) return null
        val len = buf.getInt()
        if (len < 0 || len > buf.remaining()) return null
        val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
        slice.limit(len)
        buf.position(buf.position() + len)
        return slice
    }

    private fun readLengthPrefixedByteArray(buf: ByteBuffer): ByteArray? {
        val slice = readLengthPrefixedSlice(buf) ?: return null
        val out = ByteArray(slice.remaining())
        slice.get(out)
        return out
    }

    private fun findEocdOffset(tail: ByteArray): Int? {
        for (pos in tail.size - 22 downTo 0) {
            val sig = (tail[pos].toInt() and 0xFF) or
                ((tail[pos + 1].toInt() and 0xFF) shl 8) or
                ((tail[pos + 2].toInt() and 0xFF) shl 16) or
                ((tail[pos + 3].toInt() and 0xFF) shl 24)
            if (sig == ZIP_EOCD_SIG) {
                val commentLen = (tail[pos + 20].toInt() and 0xFF) or
                    ((tail[pos + 21].toInt() and 0xFF) shl 8)
                if (pos + 22 + commentLen == tail.size) {
                    return pos
                }
            }
        }
        return null
    }

    /**
     * Respaldo JAR v1 estricto (solo si no existe APK Signing Block):
     * lee y verifica TODAS las entradas no-META-INF del archivo y exige que cada una esté
     * firmada por exactamente el mismo conjunto de certificados.
     */
    private fun verifyJarV1Complete(apkFile: File): ApkSignatureVerificationResult {
        val md = MessageDigest.getInstance("SHA-256")
        var expectedCertSet: Set<String>? = null
        var verifiedEntries = 0

        JarFile(apkFile, true).use { jar ->
            val entries = jar.entries()
            val buf = ByteArray(16 * 1024)
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || entry.name.startsWith("META-INF/")) continue
                jar.getInputStream(entry).use { input ->
                    while (input.read(buf) != -1) {
                        // JarFile verifica hashes contra MANIFEST.MF / .SF / .RSA al leer hasta EOF
                    }
                }
                val certs = entry.certificates
                if (certs.isNullOrEmpty()) {
                    return ApkSignatureVerificationResult.Invalid(
                        "Entrada sin firma en respaldo JAR v1: ${entry.name}"
                    )
                }
                val entryDigests = certs.map { cert ->
                    md.reset()
                    md.digest(cert.encoded).joinToString("") { "%02x".format(it) }
                }.toSet()
                if (expectedCertSet == null) {
                    expectedCertSet = entryDigests
                } else if (expectedCertSet != entryDigests) {
                    return ApkSignatureVerificationResult.Invalid(
                        "Certificados inconsistentes entre entradas JAR v1."
                    )
                }
                verifiedEntries++
            }
        }

        val finalCerts = expectedCertSet
        return if (verifiedEntries > 0 && !finalCerts.isNullOrEmpty()) {
            ApkSignatureVerificationResult.Verified("JAR Signature v1", finalCerts)
        } else {
            ApkSignatureVerificationResult.Invalid("El archivo no contiene una firma APK v2/v3 ni JAR v1 válida.")
        }
    }
}
