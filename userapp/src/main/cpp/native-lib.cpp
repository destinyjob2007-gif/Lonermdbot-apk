#include <jni.h>
#include <string>
#include <vector>
#include <cstring>
#include <unistd.h>
#include <fcntl.h>
#include "node.h"

// Runs Node inside this process. Node can only be started once per process, which is why
// the app runs it in its own ":engine" process and restarts the bot by restarting that process.
extern "C" JNIEXPORT jint JNICALL
Java_com_loner_userapp_NodeBridge_startNode(JNIEnv *env, jobject /*thiz*/, jobjectArray arguments, jstring logPath) {
    // everything Node prints (and any crash message) goes to a file the app can show later
    const char *lp = env->GetStringUTFChars(logPath, nullptr);
    int fd = open(lp, O_WRONLY | O_CREAT | O_TRUNC, 0600);
    env->ReleaseStringUTFChars(logPath, lp);
    if (fd >= 0) { dup2(fd, 1); dup2(fd, 2); }

    int argc = env->GetArrayLength(arguments);
    std::vector<std::string> args;
    size_t total = 0;
    for (int i = 0; i < argc; i++) {
        jstring s = (jstring) env->GetObjectArrayElement(arguments, i);
        const char *c = env->GetStringUTFChars(s, nullptr);
        args.emplace_back(c);
        env->ReleaseStringUTFChars(s, c);
        total += args.back().size() + 1;
    }
    // libuv wants the argument strings in one contiguous block
    char *block = (char *) calloc(total, sizeof(char));
    char **argv = (char **) calloc(argc + 1, sizeof(char *));
    char *cur = block;
    for (int i = 0; i < argc; i++) {
        memcpy(cur, args[i].c_str(), args[i].size() + 1);
        argv[i] = cur;
        cur += args[i].size() + 1;
    }
    return node::Start(argc, argv);
}
