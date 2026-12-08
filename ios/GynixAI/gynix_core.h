#ifndef GYNIX_CORE_H
#define GYNIX_CORE_H

typedef void (*gynix_delta_cb)(const char *text, void *ctx);

char *gynix_login(const char *base, const char *user, const char *pass);
char *gynix_register(const char *base, const char *user, const char *email, const char *pass, const char *confirm, int agree);
char *gynix_logout(const char *base, const char *user, const char *token, int all);
char *gynix_forgot(const char *base, const char *action, const char *params);
char *gynix_user(const char *base, const char *user, const char *token, const char *action, const char *params);
char *gynix_admin(const char *base, const char *user, const char *token, const char *action, const char *params);
char *gynix_chat_stream(const char *base, const char *user, const char *token, const char *model, const char *messages, gynix_delta_cb cb, void *ctx);
char *gynix_sessions(const char *base, const char *user, const char *token);
char *gynix_session_data(const char *base, const char *user, const char *token, const char *id);
char *gynix_save_session(const char *base, const char *user, const char *token, const char *id, const char *title, int starred, const char *history);
char *gynix_delete_session(const char *base, const char *user, const char *token, const char *id);
void gynix_free(char *p);

#endif
