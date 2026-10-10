package kz.digitaluniversity.digital_university.user.dto;

import kz.digitaluniversity.digital_university.user.entity.UserType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserRequestDto {
    private String name;
    private String email;
    private UserType userType;
}
