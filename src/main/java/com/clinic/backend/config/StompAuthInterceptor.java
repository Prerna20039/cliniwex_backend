package com.clinic.backend.config;

import com.clinic.backend.security.AuthUser;
import com.clinic.backend.security.JwtService;
import com.clinic.backend.security.Role;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** A patient may only listen to their own topic, and clients may not publish. */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;

    public StompAuthInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String header = accessor.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ")) {
                throw new MessageDeliveryException("Login required");
            }
            accessor.setUser(jwtService.parse(header.substring(7)).toAuthentication());
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            if (!(accessor.getUser() instanceof Authentication auth
                    && auth.getPrincipal() instanceof AuthUser user
                    && user.role() == Role.PATIENT
                    && ("/topic/stats/" + user.id()).equals(accessor.getDestination()))) {
                throw new MessageDeliveryException("Not allowed to subscribe");
            }
        } else if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new MessageDeliveryException("Clients cannot publish");
        }
        return message;
    }
}
