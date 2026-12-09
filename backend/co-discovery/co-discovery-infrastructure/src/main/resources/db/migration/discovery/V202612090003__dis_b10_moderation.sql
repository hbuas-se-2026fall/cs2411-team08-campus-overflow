-- B10-4：搜索投影区分治理隐藏与软删除，支持 RESTORE 后恢复搜索可见性。

ALTER TABLE dis_search_doc
    ADD COLUMN moderation_hidden TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否被内容治理隐藏';
