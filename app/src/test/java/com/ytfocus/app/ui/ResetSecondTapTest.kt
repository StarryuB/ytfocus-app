package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A second Reset tap while the Undo row is open must not destroy the copy the row offers (docs/SETTINGS_ROWS_STATES.md).
 * Source pins; the behavior itself is in FilterResetUndoTest.aSecondCopyWithAnEmptyCacheKeepsTheFirstCopy.
 * NOT COMPILED, NOT RUN (gradle is paused); the node check is tools/settings-rows-states.js.
 */
class ResetSecondTapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val screen = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SettingsScreen.kt")
    private val filters = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")

    @Test fun resetTapIsIgnoredWhileUndoIsOpen() {
        val handler = SrcPin.between(screen, "Entry(stringResource(R.string.reset_filters)", "mod=Modifier.focusRequester(resetFocus)")
        assertTrue("the handler must test undoOpen before it launches the reset: $handler", handler.contains("action={if(!undoOpen)scope.launch(Dispatchers.IO){"))
    }

    @Test fun onlyAKeptCopyOpensTheUndoRow() {
        val handler = SrcPin.between(screen, "Entry(stringResource(R.string.reset_filters)", "mod=Modifier.focusRequester(resetFocus)")
        assertTrue("a false result must not close or reopen the row: $handler", handler.contains("if(kept){undoEnd=") && handler.contains("undoOpen=true}"))
    }

    @Test fun oldCopyIsDeletedOnlyWhenThereIsACacheToCopy() {
        assertTrue(filters.contains("if(dir.exists()&&dir.walkTopDown().any{it.isFile}){to.deleteRecursively()valok=dir.copyRecursively(to,overwrite=true)if(!ok)to.deleteRecursively()ok}elsefalse"))
    }

    @Test fun resetAndUndoRunOneAfterTheOther() {
        assertTrue(filters.contains("funresetKeepingCopy(ctx:Context):Boolean=synchronized(this){"))
        assertTrue(filters.contains("funundoReset(ctx:Context):Boolean=synchronized(this){"))
    }
}
