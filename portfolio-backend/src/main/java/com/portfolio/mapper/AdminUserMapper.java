package com.portfolio.mapper;

import com.portfolio.dto.admin.AdminUserDto;
import com.portfolio.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AdminUserMapper {

    // User.getUsername() is the Lombok getter of the name field, not the e-mail
    @Mapping(target = "signIn", expression = "java(user.getPassword() == null "
            + "? AdminUserDto.SignIn.GOOGLE : AdminUserDto.SignIn.PASSWORD)")
    AdminUserDto toDto(User user, long purchases);
}
