package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.mock.web.*;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.dto.*;
import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.service.*;

class AccountControllerTest {
    final AccountProfileService profiles=mock(AccountProfileService.class);
    final AccountAvatarStorage avatars=mock(AccountAvatarStorage.class);
    final AccountController controller=new AccountController(profiles,avatars);
    CustomUserDetails owner;
    @BeforeEach void setup(){var user=new User();user.setId(7L);user.setUsername("owner");user.setRole(RoleType.USER);owner=new CustomUserDetails(user);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(owner,null,owner.getAuthorities()));when(profiles.find(7L)).thenReturn(user);}
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void forgedAccountIdsAndPrivilegeFieldsCannotChangeTheTargetAccount() throws Exception {
        var mvc=MockMvcBuilders.standaloneSetup(controller).setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        mvc.perform(post("/account").param("username","owner").param("id","999").param("role","ADMIN").param("active","false").param("permissionIds","99"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/account"));
        verify(profiles).update(eq(7L),argThat(form -> form.getUsername().equals("owner")),any());verify(profiles,never()).update(eq(999L),any(),any());
        assertEquals(RoleType.USER,owner.getUser().getRole());assertTrue(owner.getUser().isActive());
    }
    @Test void credentialChangesClearCurrentSessionAndRedirectForNewLogin() {
        var form=new AccountProfileForm();form.setUsername("new-owner");form.setCurrentPassword("secret-current");form.setNewPassword("secret-new");form.setConfirmPassword("secret-new");
        when(profiles.update(eq(7L),eq(form),any())).thenReturn(true);
        var request=new MockHttpServletRequest();var session=request.getSession();var response=new MockHttpServletResponse();
        assertEquals("redirect:/auth/login?accountUpdated=true",controller.save(owner,form,new BeanPropertyBindingResult(form,"profile"),new ExtendedModelMap(),request,response,new RedirectAttributesModelMap()));
        assertTrue(((MockHttpSession)session).isInvalid());assertNull(SecurityContextHolder.getContext().getAuthentication());assertNull(form.getCurrentPassword());assertNull(form.getNewPassword());assertNull(form.getConfirmPassword());
    }
    @Test void avatarReadAndRemoveAlwaysUseAuthenticatedOwnerId() throws Exception {
        when(avatars.exists(7L)).thenReturn(true);when(avatars.read(7L)).thenReturn(new byte[]{1});assertEquals(200,controller.avatar(owner).getStatusCode().value());
        controller.remove(owner,new RedirectAttributesModelMap());verify(avatars).read(7L);verify(avatars).remove(7L);
    }
}
