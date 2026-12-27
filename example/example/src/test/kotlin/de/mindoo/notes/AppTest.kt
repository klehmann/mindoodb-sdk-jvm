package de.mindoo.notes

import androidx.compose.ui.test.*
import java.io.File
import java.nio.file.Files
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class AppTest {
    /** Starts, writes a note, checks it, closes the app, and opens it again with a wrong and the right password. */
    @Test fun aNoteIsThereAfterTheNextStart() {
        val dir = Files.createTempDirectory("notes").toFile()
        try {
            val first = NoteStore(File(dir, "team"))
            runComposeUiTest {
                setContent { App(first) }
                waitUntilExactlyOneExists(hasText("Start on this computer"), 10_000)
                onNode(hasText("Name and organization") and hasSetTextAction()).performTextInput("Anna Smith/Acme")
                onNode(hasText("Password") and hasSetTextAction()).performTextInput("secret")
                onNodeWithText("Start on this computer").performClick()
                waitUntilExactlyOneExists(hasText("New note"), 20_000)
                onNode(hasText("New note") and hasSetTextAction()).performTextInput("Milk")
                onNodeWithText("Add").performClick()
                waitUntilExactlyOneExists(hasText("Milk"), 10_000)
                onNodeWithText("Anna Smith").assertExists()
                onNode(isToggleable()).performClick()
                waitUntilExactlyOneExists(isToggleable() and isOn(), 10_000)
            }
            first.close()
            val second = NoteStore(File(dir, "team"))
            runComposeUiTest {
                setContent { App(second) }
                waitUntilExactlyOneExists(hasText("Open"), 10_000)
                onNode(hasText("Password") and hasSetTextAction()).performTextInput("wrong")
                onNodeWithText("Open").performClick()
                waitUntilExactlyOneExists(hasText("That did not work"), 20_000)
                onNodeWithText("OK").performClick()
                waitUntilExactlyOneExists(hasText("Open"), 10_000)
                onNode(hasText("Password") and hasSetTextAction()).performTextInput("secret")
                onNodeWithText("Open").performClick()
                waitUntilExactlyOneExists(hasText("Milk"), 20_000)
                onNode(isToggleable()).assertIsOn()
                onNodeWithText("Delete").performClick()
                waitUntilDoesNotExist(hasText("Milk"), 10_000)
            }
            second.close()
        } finally {
            dir.deleteRecursively()
        }
    }
}
