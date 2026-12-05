package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteNoticeTest {
    @Test fun code4023() = assertEquals(R.string.err_delete_open, deleteNoticeFor(HermesException(4023, "busy")))
    @Test fun otherHermes() = assertEquals(R.string.err_delete, deleteNoticeFor(HermesException(5000, "x")))
    @Test fun io() = assertEquals(R.string.err_delete, deleteNoticeFor(IOException("x")))
}
