package io.github.filipbe.besave.access.signin

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.RemoteFiles
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SignInScreenTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val screen = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `signs in and out`() {
        open(FakeSignIn(user = null), LocalFolder(folder.root))

        screen.onNodeWithText("Sign in with Google").performClick()
        screen.onNodeWithText("Signed in as Anna").assertExists()
        screen.onNodeWithText("You can write, list and read the remote files.").assertExists()

        screen.onNodeWithText("Sign out").performClick()
        screen.onNodeWithText("Sign in with Google").assertExists()
    }

    @Test
    @Config(qualifiers = "pl")
    fun `speaks Polish on a Polish phone`() {
        open(FakeSignIn(user = null), LocalFolder(folder.root))

        screen.onNodeWithText("Zaloguj się przez Google").assertExists()
    }

    @Test
    fun `says so when the account has no access`() {
        open(FakeSignIn(user = "Stranger"), FailingFiles(AccessRefusedException()))

        screen.onNodeWithText("You have no access to BeSave.").assertExists()
    }

    @Test
    fun `asks to sign in again when the sign-in expired`() {
        open(FakeSignIn(user = "Anna"), FailingFiles(SignInExpiredException(Exception())))

        screen.onNodeWithText("Your sign-in has expired. Sign in again.").assertExists()
        screen.onNodeWithText("Sign in with Google").assertExists()
    }

    @Test
    fun `shows why the check failed`() {
        open(FakeSignIn(user = "Anna"), FailingFiles(IOException("no connection")))

        screen.onNodeWithText("The check didn't work: no connection").assertExists()
        screen.onNodeWithText("Check again").assertExists()
    }

    private fun open(signIn: SignIn, files: RemoteFiles) {
        val model = SignInViewModel(signIn, files)
        screen.setContent {
            SignInScreen(model.state, { model.signIn(screen.activity) }, model::signOut, model::checkAgain)
        }
    }
}

private class FakeSignIn(private var user: String?) : SignIn {
    override suspend fun currentUser() = user
    override suspend fun signIn(activity: Activity) = "Anna".also { user = it }
    override suspend fun signOut() {
        user = null
    }
}

private class FailingFiles(private val failure: IOException) : RemoteFiles {
    override suspend fun list() = throw failure
    override suspend fun read(name: String) = throw failure
    override suspend fun write(name: String, content: String, replaces: String?) = throw failure
}
