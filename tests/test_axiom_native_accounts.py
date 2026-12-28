#!/usr/bin/env python3
"""Host regressions for the actual account registry body and JNI thread helper, not a phone test."""
from pathlib import Path
import os,re,subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
NATIVE=ROOT/'TMessagesProj/jni'
def function(source,start,next_function):
 a=source.index(start);b=source.index(next_function,a);return source[a:b].strip()
class NativeAccounts(unittest.TestCase):
 def test_registry_identity_and_lazy_concurrency(self):
  java=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/UserConfig.java').read_text();defs=(NATIVE/'tgnet/Defines.h').read_text()
  accounts=int(re.search(r'\bMAX_ACCOUNT_COUNT\s*=\s*(\d+)',java).group(1));aux=int(re.search(r'MAX_INSTANCE_COUNT\s*=\s*MAX_ACCOUNT_COUNT\s*\+\s*(\d+)',java).group(1))
  self.assertEqual(accounts,int(re.search(r'#define MAX_ACCOUNT_COUNT (\d+)',defs).group(1)))
  self.assertEqual(aux,int(re.search(r'#define MAX_INSTANCE_COUNT \(MAX_ACCOUNT_COUNT \+ (\d+)\)',defs).group(1)))
  registry=function((NATIVE/'tgnet/ConnectionsManager.cpp').read_text(),'ConnectionsManager& ConnectionsManager::getInstance(int32_t instanceNum) {','\nint ConnectionsManager::callEvents')
  program='''#include <mutex>
#include <atomic>
#include <thread>
#include <vector>
#include <unordered_set>
#include <cstdlib>
#include <iostream>
#include <sys/wait.h>
#include <sys/resource.h>
#include <unistd.h>
#define MAX_INSTANCE_COUNT CAPACITY
static std::atomic<int> constructed{0};
class ConnectionsManager {public:int slot;explicit ConnectionsManager(int n):slot(n){constructed++;}static ConnectionsManager& getInstance(int32_t);};
REGISTRY
int main(){
 if(constructed!=0)return 1;
 auto *first=&ConnectionsManager::getInstance(0);
 if(constructed!=1 || first->slot!=0)return 2;
 std::unordered_set<ConnectionsManager*> distinct;
 for(int i=0;i<MAX_INSTANCE_COUNT;i++){auto *p=&ConnectionsManager::getInstance(i);if(p->slot!=i){std::cerr<<"slot alias at "<<i;return 3;}distinct.insert(p);}
 if(distinct.size()!=MAX_INSTANCE_COUNT)return 4;
 std::vector<std::thread> threads;
 for(int t=0;t<24;t++)threads.emplace_back([=](){for(int n=0;n<2000;n++){int slot=(t*13+n)%MAX_INSTANCE_COUNT;auto *p=&ConnectionsManager::getInstance(slot);if(p->slot!=slot)std::abort();}});
 for(auto& t:threads)t.join();if(constructed!=MAX_INSTANCE_COUNT)return 5;
 for(int bad:{-1,MAX_INSTANCE_COUNT}){pid_t p=fork();if(p==0){rlimit r{0,0};setrlimit(RLIMIT_CORE,&r);ConnectionsManager::getInstance(bad);_exit(0);}int status;waitpid(p,&status,0);if(!WIFSIGNALED(status)||WTERMSIG(status)!=SIGABRT)return 6;}
 std::cout<<"PASS: "<<MAX_INSTANCE_COUNT<<" distinct lazy native instances, concurrent lookup and invalid-slot rejection\\n";
}
'''.replace('CAPACITY',str(accounts+aux)).replace('REGISTRY',registry)
  self.compile_run(program)
  wrapper=(NATIVE/'TgNetWrapper.cpp').read_text()
  set_java=function(wrapper,'void setJava(JNIEnv *env, jclass c, jboolean useJavaByteBuffers) {','\nstatic const char *ConnectionsManagerClassPathName')
  self.assertNotIn('getInstance(',set_java)
  for r in ['TgNetWrapper.cpp','tgnet/ConnectionsManager.cpp','tgnet/ConnectionsManager.h','tgnet/ProxyCheckInfo.cpp']:self.assertNotIn('jniEnv[',(NATIVE/r).read_text())
 def test_current_thread_env_and_attachment_ownership(self):
  mock='''#pragma once
#include <thread>
#include <atomic>
using jint=int;
#define JNI_OK 0
#define JNI_EDETACHED -2
#define JNI_VERSION_1_6 0x00010006
struct JNIEnv {std::thread::id owner;void CallStaticVoidMethodV(){if(owner!=std::this_thread::get_id())std::abort();}};
struct MockState {bool attached=false;JNIEnv env;};
extern thread_local MockState state;
struct JavaVM {std::atomic<int> attaches{0},detaches{0};jint GetEnv(void **p,jint){if(!state.attached){*p=nullptr;return JNI_EDETACHED;}*p=&state.env;return JNI_OK;}jint AttachCurrentThread(JNIEnv **p,void*){if(state.attached)std::abort();state.attached=true;state.env.owner=std::this_thread::get_id();*p=&state.env;attaches++;return JNI_OK;}jint DetachCurrentThread(){if(!state.attached)std::abort();state.attached=false;detaches++;return JNI_OK;}};
'''
  program='''#include <cstdlib>
#include <thread>
#include <vector>
#include <atomic>
#include <iostream>
#include "ThreadJniEnv.h"
thread_local MockState state;
int main(){JavaVM vm;state.attached=true;state.env.owner=std::this_thread::get_id();auto *p=axiom::currentThreadJniEnv(&vm);p->CallStaticVoidMethodV();if(vm.attaches!=0)return 1;
 std::atomic<bool> go{false};std::vector<std::thread> threads;
 for(int i=0;i<20;i++)threads.emplace_back([&,i](){if(i>=16){state.attached=true;state.env.owner=std::this_thread::get_id();}while(!go.load())std::this_thread::yield();auto *own=axiom::currentThreadJniEnv(&vm);for(int j=0;j<3000;j++){auto *env=axiom::currentThreadJniEnv(&vm);if(env!=own)std::abort();env->CallStaticVoidMethodV();}});
 go=true;for(auto& t:threads)t.join();if(vm.attaches!=16||vm.detaches!=16)return 2;if(!state.attached)return 3;
 std::cout<<"PASS: 60000 thread-local callbacks; only helper-owned attachments detached\\n";}
'''
  self.compile_run(program,{'jni.h':mock,'ThreadJniEnv.h':(NATIVE/'tgnet/ThreadJniEnv.h').read_text()})
 def compile_run(self,program,headers=None):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d);(p/'test.cpp').write_text(program)
   for name,body in (headers or {}).items():(p/name).write_text(body)
   subprocess.run(['g++','-std=c++17','-O1','-g','-pthread','-Wall','-Wextra','-I',str(p),str(p/'test.cpp'),'-o',str(p/'test')],check=True,timeout=60)
   subprocess.run([str(p/'test')],check=True,timeout=30)
if __name__=='__main__':unittest.main()
