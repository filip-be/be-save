package io.github.filipbe.besave.settings.triallog

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import io.github.filipbe.besave.banks.BankException
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.orders.GmailException
import io.github.filipbe.besave.orders.NonsenseException
import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class LineTest {
    /** Messages can hold a name or an address. */
    @Test
    fun `gives only the kind and the code of a failure`() {
        val codes = mapOf(
            IOException("Kleofas owes 20.00") to "IOException",
            NoConnectionException(UnknownHostException("zegarki.example")) to "NoConnectionException<UnknownHostException",
            BankException(429, "ASPSP_RATE_LIMIT_EXCEEDED") to "BankException:429:ASPSP_RATE_LIMIT_EXCEEDED",
            BankException(400, "Jan Kowalski") to "BankException:400",
            BankException(400, "400") to "BankException:400:400",
            GmailException(403, "accessNotConfigured") to "GmailException:403:accessNotConfigured",
            NonsenseException("SerializationException") to "NonsenseException:SerializationException",
            NonsenseException("too deep") to "NonsenseException",
            IOException("Remote files answered 500 ") to "IOException:500",
            IOException("kleofas@zegarki.example", ApiException(Status(10, "kleofas@zegarki.example"))) to "IOException<ApiException:10",
        )
        for ((failure, code) in codes) assertEquals("ended failed=$code", "${Line(Event.Ended).with(Fact.Failed, failure)}")
    }
}
