// 以 shell/root 身份运行的文件操作服务 (Shizuku UserService)
// 运行进程的 UID 为 2000 (adb shell) 或 0 (root), 因此可以访问 Android/data 与 Android/obb。
package me.huidoudour.file.manager.shizuku;

interface IShizukuFileService {
    // Shizuku 保留的销毁事务号, 服务端停止用户服务时会调用
    void destroy() = 16777114;

    /**
     * 列出目录。
     * 每项格式: base64(name) \t type(0=文件,1=目录) \t size \t lastModified \t canRead \t canWrite \t isHidden \t base64(absolutePath)
     */
    List<String> list(String path, boolean showHidden) = 1;

    /** 递归搜索 root 下名称包含 query 的条目, 编码与 list 相同 */
    List<String> search(String root, String query, boolean showHidden, int maxResults) = 2;

    /** 复制文件或目录 (overwrite=false 时目标已存在则跳过) */
    void copy(String src, String dest, boolean overwrite) = 3;

    /** 移动/重命名文件或目录 */
    void move(String src, String dest, boolean overwrite) = 4;

    /** 递归删除 */
    void delete(String path) = 5;

    /** 创建空文件 */
    void createFile(String path) = 6;

    /** 创建目录 (含父目录) */
    void createDirectory(String path) = 7;

    /** 路径是否存在 */
    boolean exists(String path) = 8;

    /** 文件信息: isDirectory \t size \t lastModified \t canRead \t canWrite */
    String stat(String path) = 9;

    /** 递归统计目录: size \t fileCount \t dirCount (目录数不含根自身) */
    String statTree(String path) = 10;
}
