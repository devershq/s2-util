/**
 * S2Util Library
 *
 * Copyright 2020 - 2027 devers2 (이승수, Daejeon, Korea)
 * Contact: eseungsu.dev@gmail.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * For more information, please see the LICENSE file in the root directory.
 */
package io.github.devers2.validator.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.github.javaparser.ast.CompilationUnit;

import org.gradle.api.logging.Logger;

/** 파일 하나에 모든 검사를 실행한다. 태스크 실행 한 번 동안 DTO 정보를 파일들이 함께 쓴다. */
final class SourceAnalyzer {

    private final Logger logger;
    private final SourceModel model;
    private final FieldPathCheck fieldPaths;
    private final CriterionCheck criteria;

    /**
     * @param sourceRoots DTO 를 찾을 소스 루트들
     * @param logger      분석 결과를 남길 로거
     */
    SourceAnalyzer(List<File> sourceRoots, Logger logger) {
        this.logger = logger;
        this.model = new SourceModel(sourceRoots, logger);
        this.fieldPaths = new FieldPathCheck(model, logger);
        this.criteria = new CriterionCheck(model);
    }

    /**
     * 개별 Java 파일을 파싱하여 {@code S2Validator} 필드명 유효성, 체이닝 완결성, {@code S2BindValidator} 사용 패턴을 분석합니다.
     *
     * @param javaFile 분석할 Java 소스 파일 경로
     * @return 필드명 오류, 체이닝 완결성 오류, S2BindValidator 경고를 함께 담은 결과 (없으면 빈 목록들)
     */
    FileAnalysisResult analyze(Path javaFile) {
        List<FieldPathCheck.ValidationError> errors = new ArrayList<>();
        List<ChainingCheck.ChainingError> chainingErrors = new ArrayList<>();
        List<BindUsageCheck.BindValidatorWarning> bindWarnings = new ArrayList<>();
        List<CriterionCheck.CriterionIssue> criterionErrors = new ArrayList<>();
        List<CriterionCheck.CriterionIssue> criterionWarnings = new ArrayList<>();
        FileAnalysisResult result = new FileAnalysisResult(errors, chainingErrors, bindWarnings, criterionErrors, criterionWarnings);

        String content;
        try {
            content = readLeniently(javaFile);
        } catch (IOException e) {
            logger.debug("파일 읽기 실패: {}", javaFile.getFileName(), e);
            return result;
        }
        // S2Validator·S2BindValidator 를 언급하지 않는 파일(대부분)은 파싱하지 않는다(이전에는 모두 파싱한 뒤 소스 전체를 다시 출력해 확인)
        boolean usesValidator = content.contains("S2Validator");
        boolean usesBind = content.contains("S2BindValidator");
        if (!usesValidator && !usesBind) {
            return result;
        }

        try {
            CompilationUnit cu = model.parse(javaFile);
            if (usesValidator) {
                fieldPaths.analyze(cu, javaFile, errors, criterionWarnings);
                chainingErrors.addAll(ChainingCheck.analyze(cu, model));
                criteria.analyze(cu, criterionErrors, criterionWarnings);
            }
            if (usesBind) {
                bindWarnings.addAll(BindUsageCheck.analyze(cu, model));
            }
        } catch (Exception e) {
            // S2Validator 를 쓰는 파일을 읽지 못하면 그 파일은 검사되지 않으므로 경고로 알린다(이전에는 DEBUG 라 조용히 건너뜀)
            logger.warn("⚠️ S2Validator 를 쓰는 파일을 해석하지 못해 검사하지 못했습니다: {} ({}) | Could not parse a file that uses "
                    + "S2Validator, so it was not checked", javaFile.getFileName(), firstLine(e.getMessage()));
            result.unread = firstLine(e.getMessage());
        }
        return result;
    }

    /** UTF-8 로 읽되 잘못된 바이트는 대체 문자로(MS949 등 다른 인코딩 소스도 ASCII 식별자는 그대로 보이게, 예외 없이) */
    private static String readLeniently(Path file) throws IOException {
        return new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "";
        }
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }

    /** 한 파일을 분석한 결과: 필드명 오류 목록, 체이닝 완결성 오류 목록, S2BindValidator 사용 경고 목록을 함께 담는다 */
    static final class FileAnalysisResult {
        final List<FieldPathCheck.ValidationError> fieldErrors;
        final List<ChainingCheck.ChainingError> chainingErrors;
        final List<BindUsageCheck.BindValidatorWarning> bindValidatorWarnings;
        final List<CriterionCheck.CriterionIssue> criterionErrors;
        final List<CriterionCheck.CriterionIssue> criterionWarnings;
        /** 파일을 해석하지 못한 까닭, 해석했으면 null */
        String unread;

        FileAnalysisResult(List<FieldPathCheck.ValidationError> fieldErrors, List<ChainingCheck.ChainingError> chainingErrors,
                List<BindUsageCheck.BindValidatorWarning> bindValidatorWarnings, List<CriterionCheck.CriterionIssue> criterionErrors,
                List<CriterionCheck.CriterionIssue> criterionWarnings) {
            this.fieldErrors = fieldErrors;
            this.chainingErrors = chainingErrors;
            this.bindValidatorWarnings = bindValidatorWarnings;
            this.criterionErrors = criterionErrors;
            this.criterionWarnings = criterionWarnings;
        }
    }
}
