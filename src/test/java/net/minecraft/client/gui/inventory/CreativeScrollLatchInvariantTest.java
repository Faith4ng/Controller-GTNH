package net.minecraft.client.gui.inventory;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.controllergtnh.client.focus.adapter.CreativeScreenAdapter;

/** The creative-scroll field is discovered once, and a failed discovery permanently short-circuits retries. */
public class CreativeScrollLatchInvariantTest {

    private Field originalCurrentScroll;
    private boolean originalBroken;

    @Before
    public void preserveGlobalReflectionState() throws Exception {
        originalCurrentScroll = (Field) currentScroll().get(null);
        originalBroken = broken().getBoolean(null);
    }

    @After
    public void restoreGlobalReflectionState() throws Exception {
        currentScroll().set(null, originalCurrentScroll);
        broken().setBoolean(null, originalBroken);
    }

    @Test
    public void successfulCurrentScrollLookupIsCachedByFieldIdentity() throws Exception {
        currentScroll().set(null, null);
        broken().setBoolean(null, false);
        Method lookup = lookup();

        Field first = (Field) lookup.invoke(null);
        Field second = (Field) lookup.invoke(null);

        assertFalse(CreativeScreenAdapter.isBroken());
        assertSame("the second call must reuse the accessible field instead of probing both names", first, second);
        assertSame(
            "the cached field must belong to the creative screen",
            GuiContainerCreative.class,
            first.getDeclaringClass());
    }

    @Test
    public void brokenLatchPermanentlyPreventsAnotherFieldProbe() throws Exception {
        currentScroll().set(null, null);
        broken().setBoolean(null, true);
        Method lookup = lookup();

        assertNull(lookup.invoke(null));
        assertNull(
            "a second call must remain short-circuited even though this runtime has a matching field",
            lookup.invoke(null));
        assertTrue(CreativeScreenAdapter.isBroken());
    }

    private static Method lookup() throws Exception {
        Method method = CreativeScreenAdapter.class.getDeclaredMethod("currentScrollField");
        method.setAccessible(true);
        return method;
    }

    private static Field currentScroll() throws Exception {
        Field field = CreativeScreenAdapter.class.getDeclaredField("currentScroll");
        field.setAccessible(true);
        return field;
    }

    private static Field broken() throws Exception {
        Field field = CreativeScreenAdapter.class.getDeclaredField("broken");
        field.setAccessible(true);
        return field;
    }
}
