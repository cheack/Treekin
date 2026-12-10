package app.familygem.geni.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the Profile card offers Edit: Geni refuses edits of a private profile the account does not manage, and only those. */
class ProfileEditRuleTest {

    @Test
    fun aPrivateProfileSomeoneElseManagesIsNotEditable() = assertFalse(ProfileOverviewModel.canEdit(private = true, managed = false))

    @Test
    fun aManagedOrPublicOrUnknownProfileIsEditable() {
        assertTrue(ProfileOverviewModel.canEdit(private = true, managed = true))
        assertTrue(ProfileOverviewModel.canEdit(private = false, managed = false)) // Public: anyone on Geni may edit it
        assertTrue(ProfileOverviewModel.canEdit(private = null, managed = false)) // Geni did not say
        assertTrue(ProfileOverviewModel.canEdit(private = true, managed = null)) // Managers unknown here: Geni decides
    }
}
