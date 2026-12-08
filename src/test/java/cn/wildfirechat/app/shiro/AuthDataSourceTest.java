package cn.wildfirechat.app.shiro;

import cn.wildfirechat.app.RestResult;
import cn.wildfirechat.app.jpa.Record;
import cn.wildfirechat.app.jpa.RecordRepository;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class AuthDataSourceTest {
    private static final String MOBILE = "13800000000";

    @Mock
    private RecordRepository recordRepository;

    private AuthDataSource authDataSource;

    @Before
    public void setUp() {
        authDataSource = new AuthDataSource();
        ReflectionTestUtils.setField(authDataSource, "recordRepository", recordRepository);
    }

    @Test
    public void superCodeAllowsLoginWithoutSmsRecord() {
        ReflectionTestUtils.setField(authDataSource, "superCode", "66666");

        assertEquals(RestResult.RestCode.SUCCESS, authDataSource.verifyCode(MOBILE, "66666"));
        verify(recordRepository, never()).findById(anyString());
    }

    @Test
    public void emptySuperCodeDisablesBypass() {
        ReflectionTestUtils.setField(authDataSource, "superCode", "");
        when(recordRepository.findById(MOBILE)).thenReturn(Optional.empty());

        assertEquals(RestResult.RestCode.ERROR_CODE_INCORRECT,
                authDataSource.verifyCode(MOBILE, "66666"));
    }

    @Test
    public void incorrectSuperCodeFallsBackToSmsCode() {
        ReflectionTestUtils.setField(authDataSource, "superCode", "66666");
        Record record = new Record("123456", MOBILE);
        record.setTimestamp(System.currentTimeMillis());
        when(recordRepository.findById(MOBILE)).thenReturn(Optional.of(record));

        assertEquals(RestResult.RestCode.SUCCESS, authDataSource.verifyCode(MOBILE, "123456"));
    }

    @Test
    public void incorrectSuperCodeDoesNotOverrideInvalidSmsCode() {
        ReflectionTestUtils.setField(authDataSource, "superCode", "66666");
        when(recordRepository.findById(MOBILE)).thenReturn(Optional.empty());

        assertEquals(RestResult.RestCode.ERROR_CODE_INCORRECT,
                authDataSource.verifyCode(MOBILE, "123456"));
    }
}
