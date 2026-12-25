package com.shelfwise.dto;

import com.shelfwise.model.User.Role;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleUpdateRequestDTO {

    @NotNull(message = "Role is required")
    private Role role;
}
