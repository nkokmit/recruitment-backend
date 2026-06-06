package com.example.job_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;

import com.example.job_service.dto.recruitment.CreateRecruitmentRequestDTO;
import com.example.job_service.messaging.RecruitmentWorkflowProducer;
import com.example.job_service.model.RecruitmentRequest;
import com.example.job_service.repository.RecruitmentRequestRepository;
import com.example.job_service.utils.enums.RecruitmentRequestStatus;

/**
 * Unit test cho {@link RecruitmentRequestService}.
 *
 * Bao phủ các ca kiểm thử:
 * <ul>
 *   <li>UT_REQ_01..05 - {@code validateRequestInput()}</li>
 *   <li>UT_REQ_06..07 - {@code createRequest()}</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class RecruitmentRequestServiceTest {

    @Mock
    private RecruitmentRequestRepository recruitmentRequestRepository;

    @Mock
    private UserClient userService;

    @Mock
    private RecruitmentWorkflowProducer workflowProducer;

    @Mock
    private WorkflowClient workflowServiceClient;

    @InjectMocks
    private RecruitmentRequestService recruitmentRequestService;

    private CreateRecruitmentRequestDTO dto;

    @BeforeEach
    void setUp() {
        dto = new CreateRecruitmentRequestDTO();
        dto.setTitle("Intern");
        dto.setQuantity(5);
        dto.setDeadline(LocalDate.now().plusDays(1));
    }

    // ----------------------------------------------------------------------
    // validateRequestInput()
    // ----------------------------------------------------------------------

    @Test
    @DisplayName("UT_REQ_01 - validateRequestInput: số lượng hợp lệ không ném exception")
    void validateRequestInput_validQuantity_doesNotThrow() {
        // Title = "Intern"; Quantity = 5; Deadline = ngày mai
        assertThatCode(() -> recruitmentRequestService.validateRequestInput(dto))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT_REQ_02 - validateRequestInput: số lượng âm bị chặn")
    void validateRequestInput_negativeQuantity_throws() {
        dto.setQuantity(-5);

        assertThatThrownBy(() -> recruitmentRequestService.validateRequestInput(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Số lượng tuyển dụng phải lớn hơn 0");
    }

    @Test
    @DisplayName("UT_REQ_03 - validateRequestInput: số lượng = 0 (biên dưới) bị chặn")
    void validateRequestInput_zeroQuantity_throws() {
        dto.setQuantity(0);

        assertThatThrownBy(() -> recruitmentRequestService.validateRequestInput(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Số lượng tuyển dụng phải lớn hơn 0");
    }

    @Test
    @DisplayName("UT_REQ_04 - validateRequestInput: deadline trong quá khứ bị chặn")
    void validateRequestInput_pastDeadline_throws() {
        dto.setDeadline(LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> recruitmentRequestService.validateRequestInput(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Hạn chót tuyển dụng không được ở quá khứ");
    }

    @Test
    @DisplayName("UT_REQ_05 - validateRequestInput: deadline = hôm nay (biên) được chấp nhận")
    void validateRequestInput_todayDeadline_doesNotThrow() {
        dto.setDeadline(LocalDate.now());

        assertThatCode(() -> recruitmentRequestService.validateRequestInput(dto))
                .doesNotThrowAnyException();
    }

    // ----------------------------------------------------------------------
    // createRequest()
    // ----------------------------------------------------------------------

    @Test
    @DisplayName("UT_REQ_06 - createRequest: lưu thành công, trả về Request có ID tự sinh")
    void createRequest_dbOk_returnsSavedRequestWithId() {
        when(recruitmentRequestRepository.save(any(RecruitmentRequest.class)))
                .thenAnswer(invocation -> {
                    RecruitmentRequest toSave = invocation.getArgument(0);
                    toSave.setId(100L); // mô phỏng ID sinh tự động từ DB
                    return toSave;
                });

        RecruitmentRequest result = recruitmentRequestService.createRequest(dto);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(100L);
        assertThat(result.getTitle()).isEqualTo("Intern");
        assertThat(result.getQuantity()).isEqualTo(5);
        assertThat(result.getStatus()).isEqualTo(RecruitmentRequestStatus.DRAFT);
        verify(recruitmentRequestRepository).save(any(RecruitmentRequest.class));
    }

    @Test
    @DisplayName("UT_REQ_07 - createRequest: DB mất kết nối -> ném lỗi hệ thống thân thiện")
    void createRequest_dbDown_throwsFriendlySystemError() {
        DataAccessException dbError = new DataAccessResourceFailureException("Mất kết nối dữ liệu");
        when(recruitmentRequestRepository.save(any(RecruitmentRequest.class))).thenThrow(dbError);

        assertThatThrownBy(() -> recruitmentRequestService.createRequest(dto))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Đã xảy ra lỗi hệ thống khi lưu yêu cầu tuyển dụng. Vui lòng thử lại sau.")
                .hasCause(dbError);
    }

    @Test
    @DisplayName("UT_REQ_07b - createRequest: dữ liệu không hợp lệ thì không gọi tới repository")
    void createRequest_invalidInput_doesNotCallRepository() {
        dto.setQuantity(0);

        assertThatThrownBy(() -> recruitmentRequestService.createRequest(dto))
                .isInstanceOf(IllegalArgumentException.class);

        verify(recruitmentRequestRepository, never()).save(any(RecruitmentRequest.class));
    }
}
